package com.nuvio.app.tv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.nuvio
import kotlin.math.ceil
import kotlin.math.floor
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** The squares of a QR code, [size] in each direction. */
class QrSquares(val size: Int, private val dark: (Int, Int) -> Boolean) {
    operator fun get(x: Int, y: Int) = dark(x, y)
}

/** Web pages on a TV. A TV box has no browser, so a page is shown as a code for the phone's camera. */
object TvQr {
    /** Works the code out on this device: a sign-in link is nobody else's business. */
    var maker: (String) -> QrSquares? = { null }

    /** The page that waits to be scanned. */
    var page by mutableStateOf<String?>(null)

    /** A sign-in that ends by going back into the app it was started in: on the phone that would be the phone's own app. */
    fun comesBack(link: String) = link.substringBefore('?').substringBefore('#').trimEnd('/').endsWith("/authorize")

    /** Trakt takes the code as part of the address, so there is nothing to type. */
    fun traktLink(page: String, code: String) =
        if (page.trimEnd('/').endsWith("/activate")) "${page.trimEnd('/')}/${code.trim()}" else page
}

/** [link] as a code to scan, on a TV only. */
@Composable
fun SignInQr(link: String, modifier: Modifier = Modifier, size: Dp = 140.dp) {
    if (!TvMode.on) return
    val squares = remember(link) { runCatching { TvQr.maker(link) }.getOrNull() } ?: return
    val scan = stringResource(Res.string.tvqr_scan)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(Color.White).semantics { contentDescription = scan }) {
            // Whole pixels only, and the white edge a camera needs around it.
            val step = floor(this.size.minDimension / (squares.size + 2 * EDGE)).coerceAtLeast(1f)
            val start = ceil((this.size.minDimension - step * squares.size) / 2)
            for (y in 0 until squares.size) for (x in 0 until squares.size) {
                if (squares[x, y]) drawRect(Color.Black, Offset(start + x * step, start + y * step), Size(step, step))
            }
        }
        Text(scan, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.nuvio.colors.textSecondary, textAlign = TextAlign.Center)
    }
}

private const val EDGE = 3

/** Shows the page something wanted to open. */
@Composable
internal fun TvQrHost() {
    val link = TvQr.page ?: return
    val close = { TvQr.page = null }
    val back = TvQr.comesBack(link)
    DialogSurface(onDismissRequest = close, title = stringResource(if (back) Res.string.tvqr_phone_title else Res.string.tvqr_title)) {
        val muted = MaterialTheme.nuvio.colors.textSecondary
        if (back) {
            Text(stringResource(Res.string.tvqr_phone_text), style = MaterialTheme.typography.bodyMedium, color = muted)
        } else {
            SignInQr(link, Modifier.fillMaxWidth(), 230.dp)
            Text(
                link.removePrefix("https://").removePrefix("http://"), Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        DialogButtons { DialogButton(text = stringResource(Res.string.action_close), onClick = close) }
    }
}
