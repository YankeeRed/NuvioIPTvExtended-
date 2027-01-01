package com.nuvio.app.features.home.ticket

/** A podcast episode or a Free-Tube video that was begun and not finished. */
internal class ContinueMedia(
    val id: String,
    val title: String,
    val maker: String?,
    val picture: String?,
    val positionMs: Long,
    val durationMs: Long,
    /** When it was last on. */
    val at: Long,
    val podcast: Boolean,
    val open: () -> Unit,
    val remove: () -> Unit,
)
