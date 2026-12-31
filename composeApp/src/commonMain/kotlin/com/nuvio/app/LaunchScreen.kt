package com.nuvio.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfileBackgroundBackdrop

@Composable
internal fun LaunchScreen(
    profile: NuvioProfile?,
    backdropVisible: Boolean,
    showProfiles: Boolean,
    playIntro: Boolean,
    onIntroFinished: () -> Unit,
    onLoadingShown: () -> Unit,
    modifier: Modifier = Modifier,
    profiles: @Composable () -> Unit,
) {
    val contentTransition = updateTransition(showProfiles, label = "launch_screen")
    val currentOnLoadingShown by rememberUpdatedState(onLoadingShown)
    LaunchedEffect(contentTransition.currentState, contentTransition.isRunning) {
        if (!contentTransition.currentState && !contentTransition.isRunning) {
            withFrameNanos { }
            currentOnLoadingShown()
        }
    }
    Box(modifier = modifier) {
        AnimatedVisibility(
            visible = backdropVisible,
            enter = fadeIn(tween(NuvioTokens.Motion.cinematicMillis)),
            exit = fadeOut(tween(NuvioTokens.Motion.slowMillis)),
            modifier = Modifier.fillMaxSize(),
        ) {
            ProfileBackgroundBackdrop(
                profile = profile,
                modifier = Modifier.fillMaxSize(),
            )
        }
        contentTransition.AnimatedContent(
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                fadeIn(tween(NuvioTokens.Motion.slowMillis))
                    .togetherWith(fadeOut(tween(NuvioTokens.Motion.fastMillis)))
            },
        ) { profilesVisible ->
            if (profilesVisible) {
                profiles()
            } else {
                LoadingContent(playIntro, onIntroFinished)
            }
        }
    }
}

@Composable
private fun LoadingContent(playIntro: Boolean, onIntroFinished: () -> Unit) {
    val initialLaunch = remember { playIntro }
    // On a cold start the starfish flies in; its propeller then turns until the app is ready. Later (another
    // profile, for example) it's already there, over the profile's background.
    LaunchAnimation(
        playIntro = initialLaunch,
        onFinished = { if (initialLaunch) onIntroFinished() },
        modifier = Modifier.fillMaxSize().then(
            if (initialLaunch) Modifier.background(MaterialTheme.nuvio.colors.background) else Modifier,
        ),
    )
}
