package com.nuvio.app.features.updater

import kotlin.test.Test
import kotlin.test.assertEquals

class ReleaseNotesTest {
    @Test
    fun `indented items are the in-depth part`() {
        assertEquals(
            listOf(
                ReleaseNote.Heading("Build 200", large = true),
                ReleaseNote.Heading("Other"),
                ReleaseNote.Item("**Alerts.** You get a message."),
                ReleaseNote.Detail("Checks every 3 hours."),
                ReleaseNote.Paragraph("#1 fix"),
            ),
            parseReleaseNotes("# Build 200\r\n## Other\n- **Alerts.** You get a message.\n  - Checks every 3 hours.\n\n#1 fix"),
        )
    }

    @Test
    fun `notes cover every build since the installed one`() {
        val base = "https://github.com/me/fork/releases/download"
        val releases = listOf(100, 300, 200).joinToString(",", "[", "]") { build ->
            """{"tag_name": "mobile-test-$build", "name": "Mobile 1.1.0-test.$build", "body": "- Change $build", "assets": [
                {"name": "app.apk", "browser_download_url": "$base/mobile-test-$build/app.apk"}]}"""
        }
        fun notes(installed: Long) =
            AppUpdaterRepository.selectForkTestUpdate(releases, "me/fork", listOf("arm64-v8a"), installed)?.notes

        assertEquals("- Change 300", notes(200))
        assertEquals("- Change 300", notes(0))
        assertEquals("# Build 300\n- Change 300\n\n# Build 200\n- Change 200", notes(100))
    }
}
