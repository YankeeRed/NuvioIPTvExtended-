package com.nuvio.app.features.downloads

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.takeWhile
import java.io.File
import java.net.URI

internal actual object DownloadsPlatformDownloader {
    private var appContext: Context? = null
    private var downloadScheduler: AndroidDownloadScheduler? = null
    private val observerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun initialize(context: Context) {
        scheduler(context)
    }

    @Synchronized
    internal fun scheduler(context: Context): AndroidDownloadScheduler {
        appContext = context.applicationContext
        return downloadScheduler ?: AndroidDownloadScheduler(context.applicationContext).also { downloadScheduler = it }
    }

    /** The file inside the app that [documentUri] was before it was moved to the picked folder. */
    internal fun insideFile(documentUri: String): File? = downloadScheduler?.let { scheduler ->
        scheduler.store.transfers.value.values.firstOrNull { it.item.localFileUri == documentUri }?.let { File(scheduler.directory, it.item.fileName) }
    }

    internal fun managedTransfers(): List<AndroidDownloadTransfer> =
        downloadScheduler?.store?.transfers?.value?.values?.toList().orEmpty()

    actual fun restoreItem(item: DownloadItem): DownloadItem = downloadScheduler?.restore(item)
        ?: if (item.status == DownloadStatus.Downloading) item.copy(status = DownloadStatus.Paused) else item

    actual fun start(
        request: DownloadPlatformRequest,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
        onSuccess: (localFileUri: String, totalBytes: Long?) -> Unit,
        onFailure: (message: String) -> Unit,
        onPaused: () -> Unit,
    ): DownloadsTaskHandle {
        val scheduler = checkNotNull(downloadScheduler) { "Downloads are not initialized" }
        val transfer = scheduler.enqueue(request.item)
        val observer = observerScope.launch {
            scheduler.store.transfers.map { it[request.destinationFileName] }
                .distinctUntilChanged()
                .takeWhile { current ->
                    if (current == null || current.generation != transfer.generation) return@takeWhile false
                    val item = current.item
                    when (item.status) {
                        DownloadStatus.Downloading -> onProgress(item.downloadedBytes, item.totalBytes)
                        DownloadStatus.Completed -> onSuccess(checkNotNull(item.localFileUri), item.totalBytes)
                        DownloadStatus.Failed -> onFailure(item.errorMessage ?: "Download failed")
                        DownloadStatus.Paused -> onPaused()
                    }
                    item.status == DownloadStatus.Downloading
                }.collect()
        }
        return object : DownloadsTaskHandle {
            override fun cancel() {
                observer.cancel()
                if (scheduler.store.get(request.destinationFileName)?.generation == transfer.generation) {
                    scheduler.pause(request.destinationFileName)
                }
            }
        }
    }

    actual fun removeFile(localFileUri: String?): Boolean {
        if (localFileUri.isNullOrBlank()) return false
        if (localFileUri.startsWith("content://")) {
            val resolver = appContext?.contentResolver ?: return false
            val uri = Uri.parse(localFileUri)
            // Deleted with a file manager already is fine too.
            return runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false) || runCatching {
                val tree = DocumentsContract.buildTreeDocumentUri(uri.authority, DocumentsContract.getTreeDocumentId(uri))
                AndroidDownloadDocuments(resolver, DownloadFolder(tree.toString(), "")).isGone(uri)
            }.getOrDefault(false)
        }
        val file = localFileUri.toLocalFileOrNull() ?: return false
        return runCatching { file.delete() }.getOrDefault(false)
    }

    actual fun removePartialFile(destinationFileName: String): Boolean {
        val scheduler = downloadScheduler ?: return false
        scheduler.remove(destinationFileName)
        return true
    }

    actual fun resolveLocalFileUri(localFileUri: String?, destinationFileName: String): String? {
        if (localFileUri?.startsWith("content://") == true) {
            val resolver = appContext?.contentResolver ?: return null
            return runCatching {
                resolver.openFileDescriptor(Uri.parse(localFileUri), "r")?.use { localFileUri }
            }.getOrNull()
        }
        localFileUri
            ?.toLocalFileOrNull()
            ?.takeIf { it.exists() }
            ?.let { return it.toURI().toString() }

        val context = appContext ?: return null
        val fileName = destinationFileName.trim().takeIf { it.isNotBlank() }
            ?: localFileUri
                ?.toLocalFileOrNull()
                ?.name
                ?.takeIf { it.isNotBlank() }
            ?: return null
        val downloadsDir = File(context.filesDir, "downloads")
        val localFile = File(downloadsDir, fileName)
        return localFile.takeIf { it.exists() }?.toURI()?.toString()
    }

    actual fun openFile(localFileUri: String): Boolean {
        val context = appContext ?: return false
        val document = localFileUri.takeIf { it.startsWith("content://") }?.let(Uri::parse)
        val file = if (document == null) localFileUri.toLocalFileOrNull()?.takeIf(File::isFile) ?: return false else null
        return runCatching {
            val uri = document ?: FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file!!)
            val extension = file?.extension ?: uri.lastPathSegment.orEmpty().substringAfterLast('.', "")
            val known = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase())
            // Many emulators and readers only list themselves for a general type.
            for (type in listOfNotNull(known, "application/octet-stream", "*/*").distinct()) {
                val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (runCatching { context.startActivity(view) }.isSuccess) return true
            }
            false
        }.getOrDefault(false)
    }

    /** Opens the folder picked for downloads. Without one they are inside the app, where no file manager gets. */
    actual fun openDownloadsDirectory(): OpenedFolder {
        val context = appContext ?: return OpenedFolder.NO_FILE_MANAGER
        val picked = pickedDownloadFolder(context, ProfileRepository.activeProfileId) ?: return OpenedFolder.INSIDE_APP
        val opened = folderIntents(Uri.parse(picked.treeUri)).any { intent -> runCatching { context.startActivity(intent) }.isSuccess }
        return if (opened) OpenedFolder.OPENED else OpenedFolder.NO_FILE_MANAGER
    }

    private fun folderIntents(tree: Uri): List<Intent> {
        val id = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return emptyList()
        val directory = DocumentsContract.Document.MIME_TYPE_DIR
        // The phone's own Files app may look anywhere. Any other file manager needs to be let in, which only works for the picked tree.
        val own = Intent(Intent.ACTION_VIEW).setDataAndType(DocumentsContract.buildDocumentUri(tree.authority, id), directory)
        val other = Intent(Intent.ACTION_VIEW).setDataAndType(DocumentsContract.buildDocumentUriUsingTree(tree, id), directory)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return listOf(
            Intent(own).setPackage("com.google.android.documentsui"),
            Intent(own).setPackage("com.android.documentsui"),
            other,
            own,
        ).onEach { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    }
}

private fun String.toLocalFileOrNull(): File? {
    return runCatching {
        if (startsWith("file:")) {
            File(URI(this))
        } else {
            File(this)
        }
    }.getOrNull()
}
