package com.nuvio.app.features.updater

actual object AppUpdaterPlatform {
    internal actual val installedCode: Int
        get() = AndroidAppUpdaterPlatform.installedCode()

    internal actual fun lastRunCode(): Int? = AndroidAppUpdaterPlatform.lastRunCode()
    internal actual fun installStarted(): Boolean = AndroidAppUpdaterPlatform.installStarted()
    internal actual fun saveRun(code: Int) = AndroidAppUpdaterPlatform.saveRun(code)
    internal actual fun updateNotices(): Boolean = AndroidAppUpdaterPlatform.updateNotices()
    internal actual fun setUpdateNotices(on: Boolean) = AndroidAppUpdaterPlatform.setUpdateNotices(on)
    actual val isSupported: Boolean = true
    actual val isDebugBuild: Boolean
        get() = AndroidAppUpdaterPlatform.isDebugBuild()

    actual fun getSupportedAbis(): List<String> = AndroidAppUpdaterPlatform.getSupportedAbis()

    actual fun getIgnoredTag(): String? = AndroidAppUpdaterPlatform.getIgnoredTag()

    actual fun setIgnoredTag(tag: String?) {
        AndroidAppUpdaterPlatform.setIgnoredTag(tag)
    }

    actual fun getUpdateChannel(): String? = AndroidAppUpdaterPlatform.getUpdateChannel()

    actual fun setUpdateChannel(channel: String) {
        AndroidAppUpdaterPlatform.setUpdateChannel(channel)
    }

    actual fun deleteDownloadedApk(path: String) {
        AndroidAppUpdaterPlatform.deleteDownloadedApk(path)
    }

    actual suspend fun downloadApk(
        assetUrl: String,
        assetName: String,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): Result<String> = AndroidAppUpdaterPlatform.downloadApk(assetUrl, assetName, expectedSha256, onProgress)

    actual fun canRequestPackageInstalls(): Boolean = AndroidAppUpdaterPlatform.canRequestPackageInstalls()

    actual fun openUnknownSourcesSettings() {
        AndroidAppUpdaterPlatform.openUnknownSourcesSettings()
    }

    actual fun installDownloadedApk(path: String): Result<Unit> = AndroidAppUpdaterPlatform.installDownloadedApk(path)
}
