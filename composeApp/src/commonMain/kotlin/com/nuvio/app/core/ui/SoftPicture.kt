package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision

/** What this device can draw without stuttering. */
internal object DeviceStrength {
    /** A TV box, or a phone with little memory: decoration that is drawn anew with every frame is made in a cheaper way. */
    var weak by mutableStateOf(false)
}

/**
 * A picture out of focus, as decoration behind something. On a weak device it is a very small copy drawn large, which
 * looks nearly the same and costs nothing while scrolling.
 */
@Composable
internal fun SoftPicture(
    model: Any?,
    blur: Dp,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    alpha: Float = 1f,
) {
    val context = LocalPlatformContext.current
    val weak = DeviceStrength.weak
    val shown = remember(model, context, weak) {
        if (!weak || model == null) return@remember model
        val builder = (model as? ImageRequest)?.newBuilder(context) ?: ImageRequest.Builder(context).data(model)
        val name = ((model as? ImageRequest)?.data ?: model).toString()
        // Under a key of its own, or it would push the large one out of the memory.
        builder.size(SMALL).precision(Precision.EXACT).memoryCacheKey("soft:$name").build()
    }
    AsyncImage(shown, null, if (weak) modifier else modifier.blur(blur), alignment = alignment, contentScale = ContentScale.Crop, alpha = alpha)
}

private const val SMALL = 40
