package com.nuvio.app.features.downloads

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nuvio.app.features.updater.StarfishFallMillis
import kotlinx.coroutines.delay

/** Where the starfish on the Downloads page is. Null when it has nothing to run for. */
internal data class DownloadRun(val progress: Float, val done: Boolean)

/** The downloads the starfish runs for: those that were going since the last time it fell. */
internal class DownloadRunners {
    private val batch = mutableSetOf<String>()

    fun run(items: List<DownloadItem>): DownloadRun? {
        items.forEach { if (it.status == DownloadStatus.Downloading) batch += it.id }
        // One that was removed, or swapped for another source, doesn't count any more.
        batch.retainAll(items.mapTo(mutableSetOf()) { it.id })
        val own = items.filter { it.id in batch }
        if (own.isEmpty()) return null
        val done = own.all { it.status == DownloadStatus.Completed }
        if (!done && own.none { it.status == DownloadStatus.Downloading }) return null
        return DownloadRun(own.map { if (it.status == DownloadStatus.Completed) 1f else it.progressFraction }.average().toFloat(), done)
    }

    fun clear() = batch.clear()
}

/** Lies there for a moment after everything was saved, and is gone then. */
@Composable
internal fun rememberDownloadRun(items: List<DownloadItem>): DownloadRun? {
    val runners = remember { DownloadRunners() }
    var left by remember { mutableStateOf(0) }
    val run = remember(items, left) { runners.run(items) }
    LaunchedEffect(run?.done) {
        if (run?.done != true) return@LaunchedEffect
        delay(StarfishFallMillis + LIES_MS)
        runners.clear()
        left++
    }
    return run
}

private const val LIES_MS = 6_000L
