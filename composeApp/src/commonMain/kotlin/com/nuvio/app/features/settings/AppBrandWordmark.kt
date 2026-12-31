package com.nuvio.app.features.settings

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.starfish_logo
import nuvio.composeapp.generated.resources.starfish_wordmark
import org.jetbrains.compose.resources.painterResource

/** The app's logo: the starfish with its name beside it, or under it when [stacked]. */
@Composable
internal fun AppBrandWordmark(
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    stacked: Boolean = false,
) {
    Image(
        painter = painterResource(if (stacked) Res.drawable.starfish_logo else Res.drawable.starfish_wordmark),
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Fit,
    )
}
