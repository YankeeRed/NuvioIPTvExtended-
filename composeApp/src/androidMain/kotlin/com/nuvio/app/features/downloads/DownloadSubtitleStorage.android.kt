package com.nuvio.app.features.downloads

import android.util.AtomicFile
import java.io.File
import java.net.URI

internal actual class DownloadSubtitleStorage actual constructor(localVideoUri: String) {
    // They stay inside the app when the video moves to the picked folder.
    private val directory = File(
        if (localVideoUri.startsWith("content:")) (DownloadsPlatformDownloader.insideFile(localVideoUri)?.path ?: "missing") + ".subtitles"
        else File(URI(localVideoUri)).path + ".subtitles",
    )

    actual fun read(fileName: String): String? = synchronized(LOCK) {
        runCatching { AtomicFile(file(fileName)).readFully().decodeToString() }.getOrNull()
    }

    actual fun write(fileName: String, text: String): Unit = synchronized(LOCK) {
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create subtitle directory" }
        val file = AtomicFile(file(fileName))
        val output = file.startWrite()
        try {
            output.write(text.toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch (error: Throwable) {
            file.failWrite(output)
            throw error
        }
    }

    actual fun localFileUri(fileName: String): String? =
        file(fileName).takeIf { it.isFile }?.toURI()?.toString()

    actual fun remove() {
        directory.deleteRecursively()
    }

    private fun file(fileName: String): File {
        require(fileName.isNotBlank() && File(fileName).name == fileName && fileName != "." && fileName != "..")
        return File(directory, fileName)
    }

    private companion object {
        /** Opening an AtomicFile throws away what is being written to it at that moment. */
        val LOCK = Any()
    }
}
