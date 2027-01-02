package com.nuvio.app.features.setup

import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a fresh install is: nothing picked yet, the way picked on the first page, or through with it. */
internal enum class FirstStep { WELCOME, RESTORE, NEW, COPY, DONE }

/** Remembered in a file that signing out and updating leave alone, so the first page only comes once. */
internal object FirstStart {
    private const val FILE = "first_start"
    private val _step = MutableStateFlow<FirstStep?>(null)
    val step: StateFlow<FirstStep?> = _step.asStateFlow()

    fun load(): FirstStep = _step.value ?: read().also { _step.value = it }

    private fun read(): FirstStep {
        val saved = runCatching { LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE) }.getOrNull()?.trim()
        return FirstStep.entries.firstOrNull { it.name == saved } ?: FirstStep.WELCOME
    }

    fun go(step: FirstStep) {
        _step.value = step
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, step.name) }
    }

    /** Only for tests: the app was closed and opened again. */
    internal fun reopen() { _step.value = null }
}
