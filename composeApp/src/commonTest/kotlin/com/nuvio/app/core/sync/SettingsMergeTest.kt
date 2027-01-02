package com.nuvio.app.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class SettingsMergeTest {
    private val player = "player_settings"
    private fun settings(text: String): JsonObject = Json.parseToJsonElement(text.replace('\'', '"')).jsonObject
    private fun player(text: String) = settings("{'$player':{$text}}")

    @Test fun whatWasChangedHereAndNeverSentStays() {
        val before = player("'auto_play':'off','language':'device','speed':2")
        val merged = mergeSettings(before, own = player("'auto_play':'on','language':'en','speed':2"), server = player("'auto_play':'off','language':'device','speed':3"))
        assertEquals(player("'auto_play':'on','language':'en','speed':3"), merged.features)
        assertTrue(merged.unsent)
    }

    @Test fun aChangeOnAnotherDeviceComesIn() {
        val before = player("'auto_play':'off'")
        val merged = mergeSettings(before, own = before, server = player("'auto_play':'on'"))
        assertEquals(player("'auto_play':'on'"), merged.features)
        assertFalse(merged.unsent)
    }

    @Test fun aDeviceThatNeverHadASettingTakesItFromNobody() {
        // A new TV sends its own: the server keeps the language.
        val server = player("'auto_play':'on','language':'en'")
        val tv = player("'speed':2")
        assertEquals(player("'auto_play':'on','language':'en','speed':2"), mergeSettings(null, tv, server, tv.keys).features)
        // The server lost it: the phone keeps it and says so.
        val merged = mergeSettings(server, own = server, server = player("'auto_play':'on'"))
        assertEquals(server, merged.features)
        assertTrue(merged.unsent)
    }

    @Test fun whatWasClearedHereIsCleared() {
        val before = player("'auto_play':'on','second':'ja'")
        val own = player("'auto_play':'on'")
        val merged = mergeSettings(before, own, server = before)
        assertEquals(own, merged.features)
        assertTrue(merged.unsent)
        // Nothing here at all is a device that starts over.
        assertEquals(before, mergeSettings(before, own = player(""), server = before).features)
    }

    @Test fun theFirstTimeAPhoneKeepsHowItPlaysAndTakesTheRest() {
        val own = settings("{'$player':{'language':'en'},'theme':{'color':'red'},'cards':'big'}")
        val server = settings("{'$player':{'language':'device','speed':3},'theme':{'color':'blue'},'cards':''}")
        val merged = mergeSettings(null, own, server, setOf(player))
        assertEquals(settings("{'$player':{'language':'en','speed':3},'theme':{'color':'blue'},'cards':'big'}"), merged.features)
        assertTrue(merged.unsent)
        // Until the server has it, it still counts as not sent.
        val agreed = agreedSettings(null, merged.features, server)
        assertEquals(settings("{'$player':{'speed':3},'theme':{'color':'blue'}}"), agreed)
        assertEquals("\"en\"", mergeSettings(agreed, merged.features, server).features.getValue(player).jsonObject["language"].toString())
    }

    @Test fun onceSentItIsAgreed() {
        val own = player("'language':'en'")
        val agreed = agreedSettings(player("'language':'device'"), own, player("'language':'en','speed':3"))
        assertEquals(own, agreed)
        assertEquals(player("'language':'ja','speed':3"), mergeSettings(agreed, own, player("'language':'ja','speed':3")).features)
    }
}
