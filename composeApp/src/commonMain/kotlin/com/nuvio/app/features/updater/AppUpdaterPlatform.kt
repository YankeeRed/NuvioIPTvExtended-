package com.nuvio.app.features.updater

expect object AppUpdaterPlatform {
    internal val installedCode: Int
    /** Build that ran last time; null when nothing is known about an earlier run. */
    internal fun lastRunCode(): Int?
    /** Whether an update was handed to the system installer since [saveRun]. */
    internal fun installStarted(): Boolean
    /** Remembers this run's build and forgets a started installation. */
    internal fun saveRun(code: Int)
    /** Whether a new version is announced with a notification, also while the app is closed. */
    internal fun updateNotices(): Boolean
    internal fun setUpdateNotices(on: Boolean)
    val isSupported: Boolean
    val isDebugBuild: Boolean

    fun getSupportedAbis(): List<String>

    fun getIgnoredTag(): String?

    fun setIgnoredTag(tag: String?)

    fun getUpdateChannel(): String?

    fun setUpdateChannel(channel: String)

    fun deleteDownloadedApk(path: String)

    suspend fun downloadApk(
        assetUrl: String,
        assetName: String,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): Result<String>

    fun canRequestPackageInstalls(): Boolean

    fun openUnknownSourcesSettings()

    fun installDownloadedApk(path: String): Result<Unit>
}
