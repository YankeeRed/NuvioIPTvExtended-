package com.nuvio.app.features.torrentsearch

import platform.Foundation.NSUserDefaults

internal actual object TorrentSearchStorage {
    private const val PREFIX = "torrent_search_"

    actual fun load(profileId: Int): String? = NSUserDefaults.standardUserDefaults.stringForKey("$PREFIX$profileId")

    actual fun save(profileId: Int, payload: String?) {
        if (payload == null) NSUserDefaults.standardUserDefaults.removeObjectForKey("$PREFIX$profileId")
        else NSUserDefaults.standardUserDefaults.setObject(payload, forKey = "$PREFIX$profileId")
    }

    actual fun clear() {
        NSUserDefaults.standardUserDefaults.dictionaryRepresentation().keys.filterIsInstance<String>()
            .filter { it.startsWith(PREFIX) }
            .forEach { NSUserDefaults.standardUserDefaults.removeObjectForKey(it) }
    }
}
