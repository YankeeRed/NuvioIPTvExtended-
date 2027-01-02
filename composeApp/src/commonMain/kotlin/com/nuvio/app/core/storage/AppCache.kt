package com.nuvio.app.core.storage

/** Pictures and answers the app keeps to be faster, and can always get again. Set where the app can look after them. */
internal object AppCache {
    /** How much there is, in bytes. Reads the disk. */
    var size: (() -> Long)? = null
    /** Closes the app; what was kept is gone when it is opened again. */
    var clearAndClose: (() -> Unit)? = null
}
