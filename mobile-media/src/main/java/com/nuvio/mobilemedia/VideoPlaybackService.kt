package com.nuvio.mobilemedia

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaStyleNotificationHelper

/** Lets a Free-Tube video go on while the app isn't on screen, with a notification to control it. */
@UnstableApi
class VideoPlaybackService : Service() {
    companion object {
        private const val CHANNEL = "free_tube_playback"
        private const val NOTIFICATION = 7311
        private const val TOGGLE = "com.nuvio.mobilemedia.video.TOGGLE"
        private const val NEXT = "com.nuvio.mobilemedia.video.NEXT"
        private const val PREVIOUS = "com.nuvio.mobilemedia.video.PREVIOUS"
        private const val STOP = "com.nuvio.mobilemedia.video.STOP"
        private var running: VideoPlaybackService? = null

        // A plain start: the app is still on screen, and unlike a foreground start it may be taken back at once.
        internal fun start(context: Context) {
            runCatching { context.startService(Intent(context, VideoPlaybackService::class.java)) }
                .onFailure { MobileMedia.report("Free-Tube: no background playback, ${it.javaClass.simpleName}") }
        }

        internal fun stop(context: Context) {
            context.stopService(Intent(context, VideoPlaybackService::class.java))
        }

        internal fun refresh() { running?.show() }
    }

    override fun onCreate() {
        super.onCreate()
        running = this
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.video_playback_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val video = OutsideVideo.current
        when (intent?.action) {
            TOGGLE -> video?.let { Util.handlePlayPauseButtonAction(it.player) }
            NEXT -> video?.next?.invoke()
            PREVIOUS -> video?.previous?.invoke()
            STOP -> { end(); return START_NOT_STICKY }
        }
        show()
        return START_NOT_STICKY
    }

    private fun show() {
        // Between two videos there is none for a moment. The one that closed takes the notification along.
        val video = OutsideVideo.current ?: return
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION, notification(video), type) }
            .onFailure { MobileMedia.report("Free-Tube: no background playback, ${it.javaClass.simpleName}") }
    }

    private fun end() {
        OutsideVideo.current?.player?.pause()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** The app was swiped away. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        end()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (running === this) running = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(video: OutsideVideo): Notification {
        val about = video.player.mediaMetadata
        val playing = video.playing
        val buttons = mutableListOf<NotificationCompat.Action>()
        fun button(icon: Int, label: Int, action: String) { buttons += NotificationCompat.Action(icon, getString(label), intent(action)) }
        if (video.previous != null) button(android.R.drawable.ic_media_previous, R.string.touch_action_previous, PREVIOUS)
        button(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (playing) R.string.media_pause else R.string.media_play, TOGGLE)
        if (video.next != null) button(android.R.drawable.ic_media_next, R.string.touch_action_next, NEXT)
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_video_notification)
            .setContentTitle(about.title ?: "Free-Tube")
            .setContentText(about.artist ?: "Free-Tube")
            .setContentIntent(openAppIntent(this))
            .setDeleteIntent(intent(STOP))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(playing)
            .setStyle(MediaStyleNotificationHelper.MediaStyle(video.session).setShowActionsInCompactView(*buttons.indices.toList().toIntArray()))
        buttons.forEach(builder::addAction)
        return builder.build()
    }

    private fun intent(action: String): PendingIntent = PendingIntent.getService(
        this, action.hashCode(), Intent(this, VideoPlaybackService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

/** Back to the app as it was left. */
internal fun openAppIntent(context: Context): PendingIntent? {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
    intent.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
