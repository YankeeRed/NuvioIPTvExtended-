package com.nuvio.app.features.player

/** The buttons under the timeline. [storageId] is what a saved layout calls them. */
enum class PlayerToolbarButton(val storageId: String) {
    NEXT_EPISODE("next_episode"),
    SPEED("speed"),
    RESIZE("resize"),
    SUBTITLES("subtitles"),
    AUDIO("audio"),
    CHAPTERS("chapters"),
    QUALITY("quality"),
    SOURCES("sources"),
    EPISODES("episodes"),
    RATE("rate"),
    EXTERNAL_PLAYER("external_player"),
    PLAYBACK_INFO("playback_info"),
    SWITCH_ENGINE("switch_engine"),
    VIDEO_SETTINGS("video_settings"),
    SUBMIT_INTRO("submit_intro"),
    SLEEP_TIMER("sleep_timer"),
    DOWNLOAD_NEXT("download_next"),
}

enum class PlayerToolbarPlacement(val storageCode: String) {
    BAR("v"),

    /** Behind the arrow at the end of the row. */
    OVERFLOW("o"),
    HIDDEN("h"),
}

data class PlayerToolbarEntry(val button: PlayerToolbarButton, val placement: PlayerToolbarPlacement)

/** Which player buttons show, and in what order. Chosen with the wrench in the player. */
data class PlayerToolbarLayout(val entries: List<PlayerToolbarEntry>) {
    fun buttons(placement: PlayerToolbarPlacement): List<PlayerToolbarButton> =
        entries.filter { it.placement == placement }.map { it.button }

    fun withPlacement(button: PlayerToolbarButton, placement: PlayerToolbarPlacement): PlayerToolbarLayout =
        copy(entries = entries.map { if (it.button == button) it.copy(placement = placement) else it })

    fun moved(fromIndex: Int, toIndex: Int): PlayerToolbarLayout {
        if (fromIndex !in entries.indices || toIndex !in entries.indices || fromIndex == toIndex) return this
        return copy(entries = entries.toMutableList().apply { add(toIndex, removeAt(fromIndex)) })
    }

    fun encode(): String = entries.joinToString(",") { "${it.button.storageId}:${it.placement.storageCode}" }

    companion object {
        val Default = PlayerToolbarLayout(
            PlayerToolbarButton.entries.map {
                PlayerToolbarEntry(
                    button = it,
                    placement = if (it <= PlayerToolbarButton.CHAPTERS) PlayerToolbarPlacement.BAR else PlayerToolbarPlacement.OVERFLOW,
                )
            },
        )

        /** A button the saved layout doesn't know yet goes to the end, where it is by default. */
        fun decode(value: String?): PlayerToolbarLayout {
            val saved = value.orEmpty().split(',').mapNotNull { token ->
                val id = token.substringBefore(':').trim()
                val code = token.substringAfter(':', "").trim()
                val button = PlayerToolbarButton.entries.firstOrNull { it.storageId == id } ?: return@mapNotNull null
                PlayerToolbarEntry(
                    button = button,
                    placement = PlayerToolbarPlacement.entries.firstOrNull { it.storageCode == code } ?: PlayerToolbarPlacement.BAR,
                )
            }.distinctBy { it.button }
            if (saved.isEmpty()) return Default
            return PlayerToolbarLayout(saved + Default.entries.filter { default -> saved.none { it.button == default.button } })
        }
    }
}

/** The player buttons only some videos, devices or accounts have, and how the row is laid out. */
internal data class PlayerExtraControls(
    val layout: PlayerToolbarLayout = PlayerToolbarLayout.Default,
    val portrait: Boolean = false,
    val onRotateClick: (() -> Unit)? = null,
    val casting: Boolean = false,
    val onCastClick: (() -> Unit)? = null,
    /** Goes on with the video in Starfish on the TV. */
    val onTvClick: (() -> Unit)? = null,
    val onCustomizeClick: (() -> Unit)? = null,
    val onQualityClick: (() -> Unit)? = null,
    val rated: Boolean = false,
    val onRateClick: (() -> Unit)? = null,
    val sleepTimerOn: Boolean = false,
    val onSleepTimerClick: (() -> Unit)? = null,
    /** While the next episode is being looked up. */
    val savingNext: Boolean = false,
    val onDownloadNextClick: (() -> Unit)? = null,
)
