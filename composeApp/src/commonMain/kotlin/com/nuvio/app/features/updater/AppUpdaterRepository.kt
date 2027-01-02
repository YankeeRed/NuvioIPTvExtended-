package com.nuvio.app.features.updater

import com.nuvio.app.core.build.AppVersionConfig
import com.nuvio.app.features.addons.httpRequestRaw
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.updates_github_api_error
import org.jetbrains.compose.resources.getString

@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String? = null,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String? = null,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
internal data class GitHubAssetDto(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long? = null,
    @SerialName("content_type") val contentType: String? = null,
    val digest: String? = null,
)

@Serializable
internal data class TestBuildManifestDto(
    val versionName: String? = null,
    val versionCode: Long? = null,
    val notes: String? = null,
    val apk: TestBuildApkDto? = null,
)

@Serializable
internal data class TestBuildApkDto(
    val name: String? = null,
    val size: Long? = null,
    val sha256: String? = null,
    val url: String? = null,
)

internal class NoChannelReleaseException : IllegalStateException()

internal object AppUpdaterRepository {
    private const val PUBLIC_REPO = "homelessbrian/NuvioPlusIPTV-Mobile"
    private const val FORK_TEST_TAG = "mobile-test-"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun getLatestChannelUpdate(channel: UpdateChannel, manual: Boolean): Result<AppUpdate> =
        when {
            !UpdateConfig.IS_TEST_BUILD -> getLatestGitHubUpdate(channel, manual)
            UpdateConfig.TEST_UPDATE_REPO.isNotEmpty() -> getLatestForkTestUpdate(UpdateConfig.TEST_UPDATE_REPO)
            else -> getLatestTestUpdate()
        }

    /** A fork's test app asks the fork's own GitHub releases (mobile-test-<number>). */
    private suspend fun getLatestForkTestUpdate(repo: String): Result<AppUpdate> = runCatching {
        selectForkTestUpdate(
            requestRelease("releases?per_page=100", repo),
            repo,
            AppUpdaterPlatform.getSupportedAbis(),
            AppUpdaterPlatform.installedCode.toLong(),
        ) ?: throw NoChannelReleaseException()
    }

    /** With [installedBuild], the notes also cover the builds between that one and the newest. */
    internal fun selectForkTestUpdate(
        responseBody: String,
        repo: String,
        supportedAbis: List<String>,
        installedBuild: Long = 0L,
    ): AppUpdate? {
        val releases = json.decodeFromString<List<GitHubReleaseDto>>(responseBody)
            .filterNot(GitHubReleaseDto::draft)
            .mapNotNull { release ->
                val build = release.tagName?.takeIf { it.startsWith(FORK_TEST_TAG) }
                    ?.removePrefix(FORK_TEST_TAG)?.toLongOrNull()
                build?.let { it to release }
            }
            .sortedByDescending { (build, _) -> build }
        return releases
            .firstNotNullOfOrNull { (build, release) ->
                // The release is titled "Mobile <version name>".
                val version = release.name.orEmpty().removePrefix("Mobile ").removeSuffix("(phone + TV)").trim()
                    .takeIf { VersionUtils.parse(it) != null } ?: return@firstNotNullOfOrNull null
                val downloads = "https://github.com/$repo/releases/download/"
                val asset = chooseBestApkAsset(
                    release.assets.filter { it.browserDownloadUrl.startsWith(downloads, ignoreCase = true) },
                    supportedAbis,
                ) ?: return@firstNotNullOfOrNull null
                AppUpdate(
                    tag = version,
                    title = version,
                    notes = notesSince(installedBuild, releases.filter { it.first <= build }),
                    releaseUrl = release.htmlUrl,
                    assetName = asset.name,
                    assetUrl = asset.browserDownloadUrl,
                    assetSizeBytes = asset.size,
                    sha256 = UpdateChecksum.fromDigest(asset.digest),
                )
            }
    }

    /** Newest first. Each build's notes only list what that build changed, so skipped ones are added. */
    private fun notesSince(installedBuild: Long, releases: List<Pair<Long, GitHubReleaseDto>>): String {
        val missed = if (installedBuild <= 0) releases.take(1) else releases.filter { it.first > installedBuild }
        return missed.singleOrNull()?.second?.body
            ?: missed.joinToString("\n\n") { (build, release) -> "# Build $build\n${release.body.orEmpty()}" }
    }

    /** What the release this app was installed from says about itself. */
    suspend fun installedNotes(): String {
        val (path, repo) = when {
            !UpdateConfig.IS_TEST_BUILD -> "releases/tags/${AppVersionConfig.VERSION_NAME}" to PUBLIC_REPO
            UpdateConfig.TEST_UPDATE_REPO.isNotEmpty() ->
                "releases/tags/$FORK_TEST_TAG${AppUpdaterPlatform.installedCode}" to UpdateConfig.TEST_UPDATE_REPO
            else -> throw NoChannelReleaseException()
        }
        return json.decodeFromString<GitHubReleaseDto>(requestRelease(path, repo)).body.orEmpty()
    }

    /** The test app asks the private test service (tester key) instead of GitHub. */
    private suspend fun getLatestTestUpdate(): Result<AppUpdate> = runCatching {
        val response = httpRequestRaw(
            method = "GET",
            url = "${UpdateConfig.TEST_UPDATES_URL}/v1/updates/mobile-test/latest",
            headers = mapOf(
                "Accept" to "application/json",
                "User-Agent" to "NuvioMobile",
                "X-Tester-Key" to UpdateConfig.TESTER_KEY,
            ),
            body = "",
        )
        currentCoroutineContext().ensureActive()
        if (response.status == 404) throw NoChannelReleaseException()
        if (response.status !in 200..299) {
            error(getString(Res.string.updates_github_api_error, response.status))
        }
        selectTestUpdate(response.body, UpdateConfig.TEST_UPDATES_URL, UpdateConfig.TESTER_KEY)
            ?: throw NoChannelReleaseException()
    }

    internal fun selectTestUpdate(responseBody: String, serviceUrl: String, testerKey: String): AppUpdate? {
        val manifest = json.decodeFromString<TestBuildManifestDto>(responseBody)
        val apk = manifest.apk ?: return null
        val version = manifest.versionName?.takeIf { it.isNotBlank() } ?: return null
        val path = apk.url?.takeIf { it.isNotBlank() } ?: return null
        // Only addresses on the test service itself are followed.
        if (!path.startsWith("${serviceUrl.trimEnd('/')}/")) return null
        return AppUpdate(
            tag = version,
            title = version,
            notes = manifest.notes.orEmpty(),
            releaseUrl = null,
            assetName = apk.name?.takeIf { it.isNotBlank() } ?: "Nuvio-IPTV-Mobile-Test.apk",
            assetUrl = "$path?key=$testerKey",
            assetSizeBytes = apk.size,
            sha256 = UpdateChecksum.fromDigest(apk.sha256),
        )
    }

    private suspend fun requestRelease(path: String, repo: String = PUBLIC_REPO): String {
        val response = httpRequestRaw(
            method = "GET",
            url = "https://api.github.com/repos/$repo/$path",
            headers = mapOf(
                "Accept" to "application/vnd.github+json",
                "User-Agent" to "NuvioMobile",
            ),
            body = "",
        )
        currentCoroutineContext().ensureActive()
        if (response.status == 404) throw NoChannelReleaseException()
        if (response.status !in 200..299) {
            error(getString(Res.string.updates_github_api_error, response.status))
        }
        return response.body
    }

    private suspend fun getLatestGitHubUpdate(channel: UpdateChannel, manual: Boolean): Result<AppUpdate> = runCatching {
        val abis = AppUpdaterPlatform.getSupportedAbis()
        val update = selectUpdate(requestRelease(releasePath(channel)), channel, abis)
            ?: throw NoChannelReleaseException()
        if (!manual || channel != UpdateChannel.STABLE) return@runCatching update
        val installed = AppVersionConfig.VERSION_NAME
        val tag = ReleaseSelector.returnTag(installed, update.tag) ?: return@runCatching update
        val beta = json.decodeFromString<GitHubReleaseDto>(requestRelease("releases/tags/$tag"))
        val suffix = update.assetName.removePrefix("NuvioMobilePlusIPTV-${update.tag}-")
        val asset = ReleaseSelector.returnAssets(installed, update.tag, beta)
            .firstOrNull { it.name.endsWith("-$suffix") } ?: return@runCatching update
        update.copy(
            assetName = asset.name,
            assetUrl = asset.browserDownloadUrl,
            assetSizeBytes = asset.size,
            sha256 = UpdateChecksum.fromDigest(asset.digest),
            returnsToStable = true,
        )
    }

    internal fun releasePath(channel: UpdateChannel): String = when (channel) {
        UpdateChannel.STABLE -> "releases/latest"
        UpdateChannel.BETA -> "releases?per_page=100"
    }

    internal fun selectUpdate(
        responseBody: String,
        channel: UpdateChannel,
        supportedAbis: List<String>,
    ): AppUpdate? {
        val releases = when (channel) {
            UpdateChannel.STABLE -> listOf(json.decodeFromString<GitHubReleaseDto>(responseBody))
            UpdateChannel.BETA -> json.decodeFromString<List<GitHubReleaseDto>>(responseBody)
        }
        return ReleaseSelector.eligibleReleases(releases, channel).firstNotNullOfOrNull { release ->
            val asset = chooseBestApkAsset(release.assets, supportedAbis) ?: return@firstNotNullOfOrNull null
            val tag = release.tagName?.takeIf { VersionUtils.parse(it) != null }
                ?: release.name.orEmpty()
            AppUpdate(
                tag = tag,
                title = release.name?.takeIf { it.isNotBlank() } ?: tag,
                notes = release.body.orEmpty(),
                releaseUrl = release.htmlUrl,
                assetName = asset.name,
                assetUrl = asset.browserDownloadUrl,
                assetSizeBytes = asset.size,
                sha256 = UpdateChecksum.fromDigest(asset.digest),
            )
        }
    }

    private fun chooseBestApkAsset(
        assets: List<GitHubAssetDto>,
        supportedAbis: List<String>,
    ): GitHubAssetDto? {
        val apkAssets = assets.filter { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) ||
                asset.contentType == "application/vnd.android.package-archive"
        }
        for (abi in supportedAbis) {
            apkAssets.firstOrNull { it.name.contains(abi, ignoreCase = true) }?.let { return it }
        }
        return apkAssets.firstOrNull { asset ->
            val name = asset.name.lowercase()
            name.contains("universal") || name.contains("all")
        } ?: apkAssets.firstOrNull()
    }
}
