package com.nuvio.app.features.downloads

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadSlotsTest {
    private val slots = DownloadSlots()
    private val ends = mutableMapOf<String, CompletableDeferred<Unit>>()
    private val running get() = slots.line.value.running.map { it.itemId }
    private val waiting get() = slots.line.value.waiting.map { it.itemId }

    private fun TestScope.download(id: String, order: Long): Job {
        val end = CompletableDeferred<Unit>().also { ends[id] = it }
        return launch { slots.withSlot(id, order) { end.await() } }.also { runCurrent() }
    }

    private fun TestScope.finish(id: String) {
        ends.getValue(id).complete(Unit)
        runCurrent()
    }

    @Test
    fun `the rest wait and start in the order they were added`() = runTest {
        slots.limit.value = 2
        download("a", 1)
        download("b", 2)
        // Android may begin a later one first.
        download("d", 4)
        download("c", 3)
        assertEquals(listOf("a", "b"), running)
        assertTrue(slots.line.value.isWaiting("c"))
        finish("a")
        assertEquals(listOf("b", "c"), running)
        assertFalse(slots.line.value.isWaiting("c"))
        finish("b")
        finish("c")
        finish("d")
        assertEquals(DownloadLine(), slots.line.value)
    }

    @Test
    fun `one that is stopped gives its place away`() = runTest {
        slots.limit.value = 1
        val first = download("a", 1)
        val second = download("b", 2)
        download("c", 3)
        second.cancel()
        runCurrent()
        assertEquals(listOf("c"), waiting)
        first.cancel()
        runCurrent()
        assertEquals(listOf("c"), running)
        finish("c")
    }

    @Test
    fun `a new limit counts at once and stops nothing`() = runTest {
        ('a'..'c').forEachIndexed { i, id -> download(id.toString(), i.toLong()) }
        assertEquals(3, running.size)
        slots.limit.value = 1
        download("d", 4)
        download("e", 5)
        assertEquals(3, running.size)
        finish("a")
        assertEquals(listOf("d", "e"), waiting)
        slots.limit.value = 3
        runCurrent()
        assertEquals(listOf("b", "c", "d"), running)
        slots.limit.value = 0
        runCurrent()
        assertEquals(emptyList(), waiting)
        ('b'..'e').forEach { finish(it.toString()) }
    }
}
