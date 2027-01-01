/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.media.MediaDescription
import android.media.browse.MediaBrowser.MediaItem
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import android.service.media.MediaBrowserService
import androidx.media3.common.util.UnstableApi
import com.nuvio.mobilemedia.MobileMedia
import com.nuvio.mobilemedia.R
import java.io.File
import java.io.FileNotFoundException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Music on the car's screen. Android Auto opens this without the app being open, so it starts Music itself and then
 * hands over the session of the one player there is: what plays in the car is what plays on the phone.
 * Android's own browser service is used because it may hand over the session later, once Music is ready.
 */
@UnstableApi
class CarMusicService : MediaBrowserService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var ready: Deferred<Boolean>

    override fun onCreate() {
        super.onCreate()
        ready = scope.async {
            val started = runCatching { MobileMedia.startForCar(applicationContext) }.getOrDefault(false)
            val token = if (started) MusicPlayer.sessionToken() else null
            if (token != null) sessionToken = token
            token != null
        }
        scope.launch { if (ready.await()) followLists() }
    }

    @OptIn(FlowPreview::class)
    private suspend fun followLists() {
        combine(MusicLibrary.liked, MusicLibrary.playlists, MusicLibrary.recents, MusicAccountRepository.likedSongs, MusicDownloads.state) { _, _, _, _, _ -> }
            .drop(1).debounce(SETTLE_MS).collect {
                listOf(CarTree.RECENT, CarTree.LIKED, CarTree.PLAYLISTS, CarTree.DOWNLOADED).forEach(::notifyChildrenChanged)
            }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Your likes and playlists are only for the car, the phone itself and a watch, not for every app that asks. */
    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot? {
        if (!mayLook(this, clientPackageName, clientUid)) return null
        return BrowserRoot(CarTree.ROOT, Bundle().apply {
            putBoolean("android.media.browse.CONTENT_STYLE_SUPPORTED", true)
            putInt(STYLE_LISTS, STYLE_AS_LIST)
            putInt(STYLE_SONGS, STYLE_AS_LIST)
        })
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaItem>>) {
        result.detach()
        scope.launch {
            val items = runCatching {
                if (ready.await()) withContext(Dispatchers.IO) { tree(this@CarMusicService).children(parentId) }.map { it.toItem() }
                else listOf(MediaItem(MediaDescription.Builder().setMediaId("none").setTitle(getString(R.string.music_car_open)).build(), 0))
            }.getOrDefault(emptyList())
            runCatching { result.sendResult(items.toMutableList()) }
        }
    }

    private fun CarEntry.toItem(): MediaItem {
        val extras = Bundle()
        group?.let { extras.putString("android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT", it) }
        // Playlists are told apart by their covers.
        if (id == CarTree.PLAYLISTS) extras.putInt(STYLE_LISTS, STYLE_AS_GRID)
        return MediaItem(
            MediaDescription.Builder().setMediaId(id).setTitle(title).setSubtitle(subtitle)
                .setIconUri(picture?.let { CarArt.link(this@CarMusicService, it) }).setExtras(extras).build(),
            if (opens) MediaItem.FLAG_BROWSABLE else MediaItem.FLAG_PLAYABLE,
        )
    }

    companion object {
        private const val SETTLE_MS = 1_500L
        private const val STYLE_LISTS = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        private const val STYLE_SONGS = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
        private const val STYLE_AS_LIST = 1
        private const val STYLE_AS_GRID = 2
        private val LOOKERS = setOf(
            "com.google.android.projection.gearhead", // Android Auto
            "com.google.android.googlequicksearchbox", // the Assistant
            "com.google.android.apps.googleassistant", "com.google.android.carassistant", "com.google.android.apps.bard",
            "com.google.android.wearable.app", "com.google.android.apps.wear.companion",
            "com.android.systemui", "com.android.bluetooth", "com.google.android.bluetooth",
            "com.google.android.mediasimulator",
        )

        internal fun mayLook(context: Context, name: String, uid: Int): Boolean {
            if (uid == Process.myUid() || uid == Process.SYSTEM_UID) return true
            if (name !in LOOKERS) return false
            // The name is the asker's own word; the system knows whose it is.
            return context.packageManager.getPackagesForUid(uid)?.contains(name) == true
        }

        private var tree: Pair<MusicRuntime?, CarTree>? = null

        /** One for each profile's Music: it remembers the playlists that were opened. */
        @Synchronized
        internal fun tree(context: Context): CarTree = tree?.takeIf { it.first === MusicRuntime.current }?.second ?: CarTree(
            OpenMusic,
            CarWords(
                recent = context.getString(R.string.music_car_recent), liked = context.getString(R.string.music_car_liked),
                playlists = context.getString(R.string.music_car_playlists), downloaded = context.getString(R.string.music_car_downloaded),
                shuffle = context.getString(R.string.music_car_shuffle), yours = context.getString(R.string.music_car_yours),
                youtube = context.getString(R.string.music_car_youtube),
            ),
        ).also { tree = MusicRuntime.current to it }
    }
}

/** Covers for the car, which takes pictures only from the app itself and not from the web. */
internal object CarArt {
    private const val MOST = 2_000
    /** Only pictures handed out in a list can be asked for, so nobody can make the app fetch something else. */
    private val links = object : LinkedHashMap<String, String>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > MOST
    }

    fun link(context: Context, picture: String): Uri? {
        if (!picture.startsWith("https://")) return null
        val key = MessageDigest.getInstance("SHA-256").digest(picture.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
        synchronized(links) { links[key] = picture }
        return Uri.Builder().scheme("content").authority(context.packageName + ".carart").appendPath(key).build()
    }

    fun picture(key: String?): String? = synchronized(links) { links[key] }
}

class CarArtProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val key = uri.lastPathSegment
        val picture = CarArt.picture(key)?.takeIf { mode == "r" } ?: throw FileNotFoundException()
        val folder = File(context!!.cacheDir, "car_art").apply { mkdirs() }
        val file = File(folder, key!!)
        if (!file.exists()) {
            val part = File.createTempFile("cover", null, folder)
            try {
                val connection = URL(picture).openConnection() as HttpURLConnection
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                try { connection.inputStream.use { from -> part.outputStream().use { from.copyTo(it) } } } finally { connection.disconnect() }
                part.renameTo(file)
            } catch (e: java.io.IOException) {
                throw FileNotFoundException("No cover")
            } finally {
                part.delete()
            }
            trim(folder)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun trim(folder: File) {
        val files = folder.listFiles().orEmpty()
        if (files.size > KEPT) files.sortedBy { it.lastModified() }.take(files.size - KEPT + KEPT / 4).forEach { it.delete() }
    }

    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0

    private companion object {
        const val TIMEOUT_MS = 10_000
        const val KEPT = 400
    }
}
