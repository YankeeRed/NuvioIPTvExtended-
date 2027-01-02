package com.nuvio.app.core.storage

import android.content.Context
import com.nuvio.app.core.ui.platformExitApp
import java.io.File
import kotlin.concurrent.thread

/** Files are only taken away before anything has them open, so clearing waits for the next start. */
internal object AppCacheFiles {
    fun install(context: Context) {
        val mark = File(context.filesDir, "clear-cache")
        val old = File(context.filesDir, "old-cache")
        if (mark.exists()) {
            // Out of the way at once, so that the start doesn't wait for thousands of pictures.
            val to = File(old, System.currentTimeMillis().toString()).apply { mkdirs() }
            context.cacheDir.listFiles()?.forEach { if (!it.renameTo(File(to, it.name))) it.deleteRecursively() }
            mark.delete()
        }
        if (old.exists()) thread(name = "old cache", priority = Thread.MIN_PRIORITY) { old.deleteRecursively() }
        AppCache.size = { context.cacheDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() } }
        AppCache.clearAndClose = {
            mark.writeText("")
            platformExitApp()
        }
    }
}
