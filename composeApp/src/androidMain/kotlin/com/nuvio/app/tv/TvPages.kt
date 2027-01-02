package com.nuvio.app.tv

import android.content.ActivityNotFoundException
import android.content.Intent
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

internal fun qrSquares(link: String): QrSquares {
    val matrix = Encoder.encode(link, ErrorCorrectionLevel.M, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")).matrix
    return QrSquares(matrix.width) { x, y -> matrix.get(x, y) == 1.toByte() }
}

/** Takes the web pages the app opens on a TV, where hardly any box has a browser, and shows them to the phone instead. */
internal object TvPages {
    /** True when [intent] was taken care of. YouTube has an app on every TV, so it gets to [open] its videos first. */
    fun show(intent: Intent, open: () -> Unit): Boolean {
        val link = intent.data?.takeIf { it.scheme == "https" || it.scheme == "http" } ?: return false
        if (!TvMode.on || intent.action != Intent.ACTION_VIEW || intent.type != null || intent.`package` != null || intent.component != null) return false
        val video = link.host.orEmpty().removePrefix("www.").let { it == "youtu.be" || it == "youtube.com" } && link.path?.startsWith("/activate") != true
        if (video) try { open(); return true } catch (_: ActivityNotFoundException) { }
        TvQr.page = link.toString()
        return true
    }
}
