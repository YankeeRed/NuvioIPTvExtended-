package com.nuvio.android

import android.app.Activity
import android.os.Bundle
import com.nuvio.app.features.updater.AndroidAppUpdaterPlatform
import java.io.File

/** Only in the build for measuring: the app updates itself to itself, to see that Android prepares what it installs. */
class InstallCheckActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val copy = File(cacheDir, "updates/check.apk")
        Thread {
            copy.parentFile?.mkdirs()
            File(applicationInfo.sourceDir).copyTo(copy, overwrite = true)
            runOnUiThread {
                AndroidAppUpdaterPlatform.initialize(this)
                AndroidAppUpdaterPlatform.installDownloadedApk(copy.path)
            }
        }.start()
    }
}
