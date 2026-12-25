package com.nuvio.app.features.updater

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppUpdaterRepositoryTest {
    @Test
    fun channelsUseTheSameReleaseEndpointsAsTv() {
        assertEquals("releases/latest", AppUpdaterRepository.releasePath(UpdateChannel.STABLE))
        assertEquals("releases?per_page=100", AppUpdaterRepository.releasePath(UpdateChannel.BETA))
    }

    @Test
    fun stableAcceptsReleasesFromAnyBranch() {
        listOf("main", "master", "cmp-rewrite", "1234567").forEach { branch ->
            val response = """{
                "tag_name": "v1.1.0", "target_commitish": "$branch",
                "assets": [{"name": "app.apk", "browser_download_url": "https://example.com/app.apk"}]
            }"""
            assertEquals("v1.1.0", select(response, UpdateChannel.STABLE)?.tag)
        }
    }

    @Test
    fun stableRejectsLegacyBetaNamesEvenIfGithubMarksThemStable() {
        val response = """{
            "tag_name": "1.1.0", "name": "Beta 1.1.0 Hotfix",
            "assets": [{"name": "app.apk", "browser_download_url": "https://example.com/app.apk"}]
        }"""
        assertNull(select(response, UpdateChannel.STABLE))
    }

    @Test
    fun betaSkipsReleasesWithoutAnApkAndSortsByVersion() {
        val response = """[
            {"tag_name": "1.1.0-beta.9", "assets": [
                {"name": "app.apk", "browser_download_url": "https://example.com/beta9.apk"}]},
            {"tag_name": "1.2.0", "assets": [
                {"name": "app.ipa", "browser_download_url": "https://example.com/app.ipa"}]},
            {"tag_name": "1.1.0-beta.10", "assets": [
                {"name": "app.apk", "browser_download_url": "https://example.com/beta10.apk"}]}
        ]"""
        assertEquals("1.1.0-beta.10", select(response, UpdateChannel.BETA)?.tag)
    }

    @Test
    fun betaReceivesFinalPromotion() {
        val response = """[
            {"tag_name": "1.1.0-beta.10", "prerelease": true, "assets": [
                {"name": "app.apk", "browser_download_url": "https://example.com/beta.apk"}]},
            {"tag_name": "1.1.0", "assets": [
                {"name": "app.apk", "browser_download_url": "https://example.com/stable.apk"}]}
        ]"""
        assertEquals("1.1.0", select(response, UpdateChannel.BETA)?.tag)
    }

    @Test
    fun apkSelectionPreservesDeviceAbiPreference() {
        val response = """{
            "tag_name": "1.1.0", "assets": [
                {"name": "app-universal.apk", "browser_download_url": "https://example.com/universal.apk"},
                {"name": "app-arm64-v8a.apk", "browser_download_url": "https://example.com/arm64.apk"},
                {"name": "app-x86_64.apk", "browser_download_url": "https://example.com/x86.apk"}
            ]
        }"""
        assertEquals("app-arm64-v8a.apk", select(response, UpdateChannel.STABLE)?.assetName)
        assertEquals(
            "app-universal.apk",
            AppUpdaterRepository.selectUpdate(response, UpdateChannel.STABLE, listOf("armeabi-v7a"))?.assetName,
        )
    }

    private fun select(response: String, channel: UpdateChannel): AppUpdate? =
        AppUpdaterRepository.selectUpdate(response, channel, listOf("arm64-v8a"))
}

class UpdateChecksumTest {
    private val hash = "a".repeat(64)

    @Test
    fun githubDigestIsReadAndAnythingElseMeansNoCheck() {
        assertEquals(hash, UpdateChecksum.fromDigest("sha256:$hash"))
        assertEquals(hash, UpdateChecksum.fromDigest("SHA256:${hash.uppercase()}"))
        assertNull(UpdateChecksum.fromDigest(null))
        assertNull(UpdateChecksum.fromDigest("sha1:abc"))
        assertNull(UpdateChecksum.fromDigest("sha256:123"))
    }

    @Test
    fun aMissingChecksumPassesAndAWrongOneFails() {
        assertEquals(true, UpdateChecksum.matches(null, hash))
        assertEquals(true, UpdateChecksum.matches(hash, hash.uppercase()))
        assertEquals(false, UpdateChecksum.matches("b".repeat(64), hash))
    }

    @Test
    fun githubAssetDigestReachesTheUpdate() {
        val response = """{
            "tag_name": "1.1.0",
            "assets": [{"name": "app.apk", "browser_download_url": "https://example.com/app.apk",
                "digest": "sha256:$hash"}]
        }"""
        val update = AppUpdaterRepository.selectUpdate(response, UpdateChannel.STABLE, emptyList())
        assertEquals(hash, update?.sha256)
    }

    @Test
    fun testServiceManifestBecomesAnUpdateWithTheKeyOnlyOnTheDownloadAddress() {
        val service = "https://sync.example"
        val response = """{
            "channel": "test", "versionName": "0.6.6-test.123", "versionCode": 123, "notes": "Fixes",
            "apk": {"name": "Test-123.apk", "size": 99, "sha256": "$hash",
                "url": "$service/v1/updates/mobile-test/apk/123"}
        }"""
        val update = AppUpdaterRepository.selectTestUpdate(response, service, "key123")!!
        assertEquals("0.6.6-test.123", update.tag)
        assertEquals("Fixes", update.notes)
        assertEquals("$service/v1/updates/mobile-test/apk/123?key=key123", update.assetUrl)
        assertEquals(hash, update.sha256)
        assertEquals(99L, update.assetSizeBytes)
    }

    @Test
    fun testServiceAddressesOnOtherHostsAreNotFollowed() {
        val response = """{
            "versionName": "0.6.6-test.123",
            "apk": {"name": "x.apk", "url": "https://evil.example/x.apk"}
        }"""
        assertNull(AppUpdaterRepository.selectTestUpdate(response, "https://sync.example", "key123"))
    }

    @Test
    fun forkTestBuildsUpdateFromTheNewestTestRelease() {
        val base = "https://github.com/me/fork/releases/download"
        fun release(number: Int, extra: String = "", url: String = "$base/mobile-test-$number/app.apk") = """{
            "tag_name": "mobile-test-$number", "name": "Mobile 1.1.0-test.$number+beta.10", "prerelease": true, $extra
            "body": "Notes $number", "assets": [
                {"name": "source.tar.gz", "browser_download_url": "$base/mobile-test-$number/source.tar.gz"},
                {"name": "app.apk", "browser_download_url": "$url", "digest": "sha256:$hash"}]
        }"""
        fun select(vararg releases: String) = AppUpdaterRepository.selectForkTestUpdate(
            releases.joinToString(",", "[", "]"), "Me/Fork", listOf("arm64-v8a"),
        )

        val publicRelease = """{"tag_name": "9.0.0", "name": "9.0.0", "assets": [
            {"name": "app.apk", "browser_download_url": "$base/9.0.0/app.apk"}]}"""
        val update = select(release(99), publicRelease, release(200), release(300, extra = "\"draft\": true,"))!!
        assertEquals("1.1.0-test.200+beta.10", update.tag)
        assertEquals("Notes 200", update.notes)
        assertEquals("$base/mobile-test-200/app.apk", update.assetUrl)
        assertEquals(hash, update.sha256)

        assertNull(select(publicRelease))
        assertNull(select(release(400, url = "https://evil.example/app.apk")))
    }

    @Test
    fun newerTestBuildsCompareAsNewer() {
        assertEquals(true, VersionUtils.isRemoteNewer("0.6.6-test.200", "0.6.6-test.99"))
        assertEquals(false, VersionUtils.isRemoteNewer("0.6.6-test.99", "0.6.6-test.200"))
        assertEquals(true, VersionUtils.isRemoteNewer("1.1.0-test.300+beta.10", "1.1.0-test.200+beta.8"))
        // Test builds named the old way still see the next one.
        assertEquals(true, VersionUtils.isRemoteNewer("1.1.0-test.300+beta.10", "1.1.0-beta.8-test.200"))
        assertEquals(true, VersionUtils.isRemoteNewer("1.1.0-test.300+beta.10", "1.1.0-beta.10-test.200"))
    }
}
