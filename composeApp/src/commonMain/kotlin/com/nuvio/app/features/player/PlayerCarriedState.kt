package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamSubtitle

/**
 * The audio, subtitle and volume choices of a video that moves to the floating player, so the full
 * player shows them again (and doesn't choose tracks anew) when it takes the same engine back.
 */
internal class PlayerCarriedState(runtime: PlayerScreenRuntime) {
    private val externalSubtitles: List<StreamSubtitle> = runtime.externalSubtitles
    private val audioTracks = runtime.audioTracks
    private val subtitleTracks = runtime.subtitleTracks
    private val selectedAudioIndex = runtime.selectedAudioIndex
    private val selectedSubtitleIndex = runtime.selectedSubtitleIndex
    private val selectedAddonSubtitleId = runtime.selectedAddonSubtitleId
    private val useCustomSubtitles = runtime.useCustomSubtitles
    private val preferredAudioSelectionApplied = runtime.preferredAudioSelectionApplied
    private val appliedAudioPreferences = runtime.appliedAudioPreferences
    private val preferredSubtitleSelectionApplied = runtime.preferredSubtitleSelectionApplied
    private val isUserExplicitAudioSelection = runtime.isUserExplicitAudioSelection
    private val isUserExplicitSubtitleSelection = runtime.isUserExplicitSubtitleSelection
    private val hasScannedTextTracksOnce = runtime.hasScannedTextTracksOnce
    private val trackPreferenceRestoreApplied = runtime.trackPreferenceRestoreApplied
    private val subtitleDelayMs = runtime.subtitleDelayMs
    private val audioDelayMs = runtime.audioDelayMs
    private val audioAmplificationDb = runtime.audioAmplificationDb
    private val centerMixLevelDb = runtime.centerMixLevelDb

    fun restoreTo(runtime: PlayerScreenRuntime) {
        runtime.externalSubtitles = externalSubtitles
        runtime.audioTracks = audioTracks
        runtime.subtitleTracks = subtitleTracks
        runtime.selectedAudioIndex = selectedAudioIndex
        runtime.selectedSubtitleIndex = selectedSubtitleIndex
        runtime.selectedAddonSubtitleId = selectedAddonSubtitleId
        runtime.useCustomSubtitles = useCustomSubtitles
        runtime.preferredAudioSelectionApplied = preferredAudioSelectionApplied
        runtime.appliedAudioPreferences = appliedAudioPreferences
        runtime.preferredSubtitleSelectionApplied = preferredSubtitleSelectionApplied
        runtime.isUserExplicitAudioSelection = isUserExplicitAudioSelection
        runtime.isUserExplicitSubtitleSelection = isUserExplicitSubtitleSelection
        runtime.hasScannedTextTracksOnce = hasScannedTextTracksOnce
        runtime.trackPreferenceRestoreApplied = trackPreferenceRestoreApplied
        runtime.subtitleDelayMs = subtitleDelayMs
        runtime.audioDelayMs = audioDelayMs
        runtime.audioAmplificationDb = audioAmplificationDb
        runtime.centerMixLevelDb = centerMixLevelDb
    }
}
