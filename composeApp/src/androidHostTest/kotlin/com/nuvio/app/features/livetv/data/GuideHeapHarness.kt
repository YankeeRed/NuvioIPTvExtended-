package com.nuvio.app.features.livetv.data

import com.nuvio.app.features.livetv.model.EpgProgram
import java.lang.ref.Reference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Run this main with the Android host-test JVM classpath, in a fresh JVM on each revision. */
internal object GuideHeapHarness {
    private const val CHANNELS = 40_000
    private const val SLOTS = 20

    @JvmStatic
    fun main(args: Array<String>) {
        val light = args.singleOrNull() == "light"
        parse(100, light) // Warm the parser and class loading before measuring.
        val baseline = usedHeap()
        val rows = parse(CHANNELS, light)
        val retained = usedHeap() - baseline
        check(rows.size == CHANNELS && rows.values.sumOf { it.size } == CHANNELS * SLOTS)
        println("${if (light) "Light XMLTV fixture" else "Full XMLTV fixture"}: $CHANNELS channels × $SLOTS, retained $retained bytes")
        Reference.reachabilityFence(rows)
    }

    private fun usedHeap(): Long {
        val runtime = Runtime.getRuntime()
        return (1..3).map {
            System.gc()
            runtime.totalMemory() - runtime.freeMemory()
        }.min()
    }

    private fun parse(channels: Int, light: Boolean): Map<String, List<EpgProgram>> {
        val clock = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val times = List(SLOTS + 1) { clock.format(Date(1_800_000_000_000L + it * 2_700_000L)) }
        val rows = HashMap<String, List<EpgProgram>>(channels)
        val xml = sequence {
            yield("<tv>")
            repeat(channels) { channel ->
                yield(buildString {
                    repeat(SLOTS) { slot ->
                        val show = (channel * 13 + slot) % 600
                        // Common titles appear on regional affiliates, but some have unique local listings.
                        val tag = if ((channel + slot) % 5 == 0) "$channel-$slot" else "$show"
                        append("<programme channel=\"channel-$channel\" start=\"${times[slot]}\" stop=\"${times[slot + 1]}\">")
                        append("<title>Evening programme $tag</title><icon src=\"https://example.invalid/art/$show.jpg\"/>")
                        if (!light) {
                            append("<category>Entertainment</category><desc>Programme $tag features interviews, highlights, and ")
                            append("a look at the stories behind today's headlines, with more from our studio guests and local reporters.</desc>")
                        }
                        append("</programme>")
                    }
                })
            }
            yield("</tv>")
        }
        val result = XmltvParser.parse(xml, Long.MIN_VALUE, Long.MAX_VALUE, onPrograms = { channel, listings ->
            rows[channel] = listings
        }) { null }
        check(result.error == null) { result.error.orEmpty() }
        return rows
    }
}
