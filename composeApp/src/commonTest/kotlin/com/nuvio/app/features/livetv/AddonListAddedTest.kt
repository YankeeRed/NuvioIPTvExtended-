package com.nuvio.app.features.livetv

import com.nuvio.app.features.livetv.data.AddonChannels
import com.nuvio.app.features.livetv.model.PlaylistSource
import kotlin.test.Test
import kotlin.test.assertEquals

class AddonListAddedTest {
    private fun list(id: String, url: String, catalog: String) =
        PlaylistSource(id = id, name = id, url = url, providerKind = PlaylistSource.ADDON_TYPE, addonType = "tv", addonCatalog = catalog)

    @Test
    fun `a list is ticked only when that very list was added`() {
        val playlists = listOf(
            list("news", "https://a.example/manifest.json", "news"),
            list("other", "https://b.example/manifest.json", "sports"),
            PlaylistSource(id = "m3u", name = "m3u", url = "https://a.example/manifest.json"),
        )
        fun added(url: String, catalog: String) = AddonChannels.addedAs(playlists, url, "tv", catalog).map { it.id }
        assertEquals(listOf("news"), added("https://a.example/manifest.json", "news"))
        assertEquals(listOf("news"), added("https://a.example", "news"))
        assertEquals(emptyList(), added("https://a.example/manifest.json", "sports"))
        assertEquals(emptyList(), AddonChannels.addedAs(playlists, "https://a.example", "channel", "news").map { it.id })
    }
}
