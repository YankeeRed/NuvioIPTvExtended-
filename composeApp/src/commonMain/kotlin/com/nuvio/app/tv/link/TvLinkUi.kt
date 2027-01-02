package com.nuvio.app.tv.link

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.tv.TvMode
import com.nuvio.app.tv.rememberTvFirstFocus
import com.nuvio.app.tv.tvFocus
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Over the whole app: the remote on a phone, and the code a phone is paired with. */
@Composable
internal fun TvLinkHostView() {
    if (!TvLinkNet.available) return
    if (TvMode.on) LifecycleStartEffect(Unit) {
        TvLinkHost.start()
        onStopOrDispose { TvLinkHost.stop() }
    }
    val host by TvLinkHost.state.collectAsStateWithLifecycle()
    val phone by TvLinkPhone.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(Unit) {
        TvLinkPhone.resume()
        onStopOrDispose { }
    }
    Box(Modifier.fillMaxSize()) {
        if (!phone.open && phone.tv != null) RemoteTab(Modifier.align(Alignment.CenterEnd))
        AnimatedVisibility(phone.open, enter = fadeIn() + slideInVertically { it / 6 }, exit = fadeOut() + slideOutVertically { it / 6 }) {
            InFront(phone.open, TvLinkPhone::hide) { TvLinkPhonePage(phone, TvLinkPhoneActions.Real) }
        }
        if (host.code != null || host.paired != null) {
            InFront(true, TvLinkHost::hideCode) { TvLinkCodePage(host.code, host.paired, remember(host.code) { TvLinkNet.address() }, TvLinkHost::hideCode) }
            LaunchedEffect(host.paired) { if (host.paired != null) { delay(6_000); TvLinkHost.hidePaired() } }
        }
    }
}

/** On a TV in a window of its own, so that the remote can't wander off to the page below. */
@Composable
private fun InFront(open: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    if (TvMode.on) {
        if (open) Dialog(onBack, DialogProperties(usePlatformDefaultWidth = false)) { content() }
    } else {
        PlatformBackHandler(enabled = open, onBack = onBack)
        content()
    }
}

/** What the page can do, so that it can be drawn without a TV. */
internal interface TvLinkPhoneActions {
    fun hide()
    fun connect(friend: TvLinkFriend)
    fun pair(place: TvLinkPlace, code: String)
    fun forget(friend: TvLinkFriend)
    fun disconnect()
    fun press(key: TvKey)
    fun seek(positionMs: Long)
    fun type(text: String, done: Boolean)
    fun signTvIn()
    fun copySetup()

    object Real : TvLinkPhoneActions {
        override fun hide() = TvLinkPhone.hide()
        override fun connect(friend: TvLinkFriend) = TvLinkPhone.connect(friend)
        override fun pair(place: TvLinkPlace, code: String) = TvLinkPhone.pair(place, code)
        override fun forget(friend: TvLinkFriend) = TvLinkPhone.forget(friend)
        override fun disconnect() = TvLinkPhone.disconnect()
        override fun press(key: TvKey) = TvLinkPhone.press(key)
        override fun seek(positionMs: Long) = TvLinkPhone.seek(positionMs)
        override fun type(text: String, done: Boolean) = TvLinkPhone.type(text, done)
        override fun signTvIn() = TvLinkPhone.signTvIn()
        override fun copySetup() = TvLinkPhone.copySetup()
    }
}

/** At the edge while the TV plays: back to the remote. */
@Composable
private fun RemoteTab(modifier: Modifier) {
    val colors = MaterialTheme.nuvio.colors
    Box(
        modifier.size(width = 40.dp, height = 60.dp).clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)).background(colors.accent)
            .clickable(role = Role.Button) { TvLinkPhone.open() },
        Alignment.Center,
    ) { Icon(Icons.Rounded.Tv, stringResource(Res.string.tvlink_open_remote), Modifier.size(24.dp), tint = colors.onAccent) }
}

@Composable
private fun Page(content: @Composable () -> Unit) {
    // Nothing below it gets a touch.
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing).imePadding(),
        Alignment.TopCenter,
    ) { content() }
}

@Composable
internal fun TvLinkCodePage(code: String?, paired: String?, address: String?, onClose: () -> Unit) = Page {
    val colors = MaterialTheme.nuvio.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (code == null) {
            TicketTitle(stringResource(Res.string.tvlink_paired_title), 40.sp)
            Text(
                stringResource(Res.string.tvlink_paired_text, paired.orEmpty()), Modifier.widthIn(max = 620.dp),
                style = MaterialTheme.typography.titleMedium, color = colors.textMuted, textAlign = TextAlign.Center,
            )
        } else {
            TicketTitle(stringResource(Res.string.tvlink_code_title), 34.sp)
            Text(
                TvLinkCode.shown(code), Modifier.clip(RoundedCornerShape(10.dp)).background(colors.surfaceCard).padding(horizontal = 26.dp, vertical = 14.dp),
                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp),
                color = colors.accent, maxLines = 1,
            )
            Column(Modifier.widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Res.string.tvlink_code_step1, Res.string.tvlink_code_step2, Res.string.tvlink_code_step3).forEachIndexed { i, step ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TicketTitle("${i + 1}", 22.sp, color = colors.accent)
                        Text(stringResource(step), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    }
                }
            }
            if (address != null) Text(stringResource(Res.string.tvlink_code_address, address), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        }
        Button(onClick = onClose, modifier = Modifier.tvFocus(rememberTvFirstFocus())) { Text(stringResource(Res.string.action_close)) }
    }
}

@Composable
internal fun TvLinkPhonePage(state: TvLinkPhoneState, actions: TvLinkPhoneActions) = Page {
    val colors = MaterialTheme.nuvio.colors
    Column(Modifier.fillMaxSize().widthIn(max = 760.dp).padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TicketTitle(state.tv?.name ?: stringResource(Res.string.tvlink_title), 26.sp)
                if (state.tv != null) Text(stringResource(Res.string.tvlink_connected), style = MaterialTheme.typography.labelMedium, color = colors.accent)
            }
            if (state.tv != null) TextButton(onClick = actions::disconnect) { Text(stringResource(Res.string.tvlink_other)) }
            RoundKey(Icons.Rounded.Close, stringResource(Res.string.action_close), 44, onClick = actions::hide)
        }
        Trouble(state)
        if (state.tv == null) Places(state, actions) else Remote(state, actions)
    }
}

@Composable
private fun Trouble(state: TvLinkPhoneState) {
    val colors = MaterialTheme.nuvio.colors
    val text = when (state.trouble) {
        TvLinkTrouble.UNREACHABLE -> stringResource(Res.string.tvlink_unreachable)
        TvLinkTrouble.WRONG_CODE -> stringResource(Res.string.tvlink_wrong_code)
        TvLinkTrouble.FORGOTTEN -> stringResource(Res.string.tvlink_forgotten)
        TvLinkTrouble.NOT_READY -> stringResource(Res.string.tvlink_not_ready)
        TvLinkTrouble.NOT_STARTED -> stringResource(Res.string.tvlink_not_started)
        null -> state.sending?.let { stringResource(if (state.tv == null) Res.string.tvlink_will_play else Res.string.tvlink_sending, it) } ?: return
    }
    Text(
        text, Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(6.dp)).background(colors.surfaceCard).padding(12.dp),
        style = MaterialTheme.typography.bodyMedium, color = if (state.trouble != null) colors.accent else colors.textPrimary,
    )
}

@Composable
private fun Places(state: TvLinkPhoneState, actions: TvLinkPhoneActions) {
    val colors = MaterialTheme.nuvio.colors
    var picked by remember { mutableStateOf<TvLinkPlace?>(null) }
    var typing by remember { mutableStateOf(false) }
    if (state.connecting) {
        Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CircularProgressIndicator()
            Text(stringResource(Res.string.tvlink_connecting), color = colors.textMuted)
        }
        return
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val place = picked
        if (place != null || typing) {
            CodeEntry(place, onBack = { picked = null; typing = false }) { where, code -> actions.pair(where, code) }
            return@Column
        }
        state.friends.forEach { friend ->
            PlaceRow(friend.name, stringResource(if (state.nearby.any { it.id == friend.id }) Res.string.tvlink_row_ready else Res.string.tvlink_row_known), onClick = { actions.connect(friend) }) {
                RoundKey(Icons.Rounded.Close, stringResource(Res.string.tvlink_forget), 40) { actions.forget(friend) }
            }
        }
        val fresh = state.nearby.filter { place -> state.friends.none { it.id == place.id } }
        fresh.forEach { PlaceRow(it.name, stringResource(Res.string.tvlink_row_new), onClick = { picked = it }) }
        if (fresh.isEmpty() && state.friends.isEmpty()) Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
            Text(stringResource(Res.string.tvlink_looking), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
        Text(stringResource(Res.string.tvlink_help), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        TextButton(onClick = { typing = true }) { Text(stringResource(Res.string.tvlink_type_address)) }
    }
}

@Composable
private fun PlaceRow(name: String, line: String, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.nuvio.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.surfaceCard).clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Rounded.Tv, null, Modifier.size(30.dp), tint = colors.accent)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        }
        trailing()
    }
}

@Composable
private fun CodeEntry(place: TvLinkPlace?, onBack: () -> Unit, onPair: (TvLinkPlace, String) -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    var code by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    val clean = TvLinkCode.clean(code)
    val ready = clean.length == TvLinkCode.LENGTH && (place != null || address.isNotBlank())
    fun go() {
        if (!ready) return
        val typed = address.trim().removePrefix("http://").trimEnd('/')
        onPair(place ?: TvLinkPlace("", "", typed.substringBefore(':'), typed.substringAfter(':', "").toIntOrNull() ?: TV_LINK_PORT), clean)
    }
    Text(
        stringResource(Res.string.tvlink_enter_code, place?.name ?: stringResource(Res.string.tvlink_the_tv)),
        style = MaterialTheme.typography.titleMedium, color = colors.textPrimary,
    )
    if (place == null) OutlinedTextField(
        address, { address = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(Res.string.tvlink_address)) },
        placeholder = { Text("192.168.1.20") }, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
    )
    OutlinedTextField(
        code, { code = it.uppercase().take(12) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(Res.string.tvlink_code)) },
        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 26.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { go() }),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onBack) { Text(stringResource(Res.string.action_back)) }
        Button(onClick = ::go, enabled = ready) { Text(stringResource(Res.string.tvlink_pair)) }
    }
}

@Composable
private fun Remote(state: TvLinkPhoneState, actions: TvLinkPhoneActions) {
    val status = state.status
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (status != null && !status.signedIn) SignInCard(state.signIn, actions)
        // A new one wants it first; on one in use it waits at the bottom.
        val copyFirst = status?.signedIn == true && (status.fresh || !status.isTv)
        if (copyFirst) CopyCard(state.copy, actions)
        if (status?.isTv == false) return@Column
        status?.field?.let { Keyboard(it, actions) }
        status?.playing?.let { NowOnTv(it, actions) }
        Arrows(actions)
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundKey(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.action_back), 58, filled = true) { actions.press(TvKey.BACK) }
            RoundKey(Icons.AutoMirrored.Rounded.VolumeDown, stringResource(Res.string.tvlink_quieter), 58, filled = true) { actions.press(TvKey.QUIETER) }
            RoundKey(Icons.AutoMirrored.Rounded.VolumeOff, stringResource(Res.string.tvlink_mute), 58, filled = true) { actions.press(TvKey.MUTE) }
            RoundKey(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(Res.string.tvlink_louder), 58, filled = true) { actions.press(TvKey.LOUDER) }
        }
        if (status?.signedIn == true && !copyFirst) CopyCard(state.copy, actions)
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.nuvio.colors.surfaceCard).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

@Composable
private fun SignInCard(step: TvSignIn?, actions: TvLinkPhoneActions) = Card {
    val colors = MaterialTheme.nuvio.colors
    val auth by AuthRepository.state.collectAsStateWithLifecycle()
    val here = (auth as? AuthState.Authenticated)?.isAnonymous == false
    Text(stringResource(Res.string.tvlink_signin_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
    Text(
        stringResource(
            when (step) {
                TvSignIn.ASKING -> Res.string.tvlink_signin_asking
                TvSignIn.DONE -> Res.string.tvlink_signin_done
                TvSignIn.BY_HAND -> Res.string.tvlink_signin_by_hand
                null -> if (here) Res.string.tvlink_signin_text else Res.string.tvlink_signin_server_only
            },
        ),
        style = MaterialTheme.typography.bodyMedium, color = colors.textMuted,
    )
    when (step) {
        TvSignIn.ASKING, TvSignIn.DONE -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
        else -> Button(onClick = actions::signTvIn) { Text(stringResource(if (here) Res.string.tvlink_signin_button else Res.string.tvlink_signin_server)) }
    }
}

@Composable
private fun CopyCard(copy: TvCopy?, actions: TvLinkPhoneActions) = Card {
    val colors = MaterialTheme.nuvio.colors
    Text(stringResource(Res.string.tvlink_copy_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
    Text(
        stringResource(
            when (copy) {
                TvCopy.SENDING -> Res.string.tvlink_copy_sending
                TvCopy.DONE -> Res.string.tvlink_copy_done
                TvCopy.NOTHING -> Res.string.tvlink_copy_nothing
                TvCopy.FAILED -> Res.string.tvlink_copy_failed
                null -> Res.string.tvlink_copy_text
            },
        ),
        style = MaterialTheme.typography.bodyMedium, color = colors.textMuted,
    )
    when (copy) {
        TvCopy.SENDING -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
        TvCopy.DONE -> Unit
        else -> Button(onClick = actions::copySetup) { Text(stringResource(Res.string.tvlink_copy_button)) }
    }
}

@Composable
private fun Keyboard(field: Field, actions: TvLinkPhoneActions) = Card {
    // What is typed here counts; the TV only says what was there before.
    var text by remember { mutableStateOf(field.text) }
    var typed by remember { mutableStateOf(false) }
    LaunchedEffect(field.text) { if (!typed) text = field.text }
    LaunchedEffect(text) { if (typed) { delay(1_500); typed = false } }
    OutlinedTextField(
        text, { text = it; typed = true; actions.type(it, false) }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(Res.string.tvlink_type)) },
        visualTransformation = if (field.secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = !field.secret, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { actions.type(text, true) }),
    )
}

@Composable
private fun NowOnTv(playing: Playing, actions: TvLinkPhoneActions) = Card {
    val colors = MaterialTheme.nuvio.colors
    Text(playing.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    playing.line?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    if (!playing.live && playing.durationMs > 0) {
        var dragged by remember { mutableFloatStateOf(-1f) }
        Slider(
            value = if (dragged >= 0) dragged else (playing.positionMs.toFloat() / playing.durationMs).coerceIn(0f, 1f), onValueChange = { dragged = it },
            onValueChangeFinished = { if (dragged >= 0) actions.seek((dragged * playing.durationMs).toLong()); dragged = -1f },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val at = if (dragged >= 0) (dragged * playing.durationMs).toLong() else playing.positionMs
            Text(clock(at), style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
            Text(clock(playing.durationMs), style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (!playing.live) RoundKey(Icons.Rounded.Replay10, stringResource(Res.string.tvlink_back_10), 54) { actions.press(TvKey.BACK_10) }
        RoundKey(
            if (playing.on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringResource(if (playing.on) Res.string.tvlink_pause else Res.string.action_play), 68, accent = true,
        ) { actions.press(TvKey.PLAY_PAUSE) }
        if (!playing.live) RoundKey(Icons.Rounded.Forward10, stringResource(Res.string.tvlink_forward_10), 54) { actions.press(TvKey.FORWARD_10) }
    }
}

internal fun clock(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    fun two(n: Long) = n.toString().padStart(2, '0')
    return if (s >= 3600) "${s / 3600}:${two(s / 60 % 60)}:${two(s % 60)}" else "${s / 60}:${two(s % 60)}"
}

@Composable
private fun Arrows(actions: TvLinkPhoneActions) {
    val colors = MaterialTheme.nuvio.colors
    Box(Modifier.size(236.dp).clip(CircleShape).background(colors.surfaceCard)) {
        RoundKey(Icons.Rounded.KeyboardArrowUp, stringResource(Res.string.tvlink_up), 76, Modifier.align(Alignment.TopCenter)) { actions.press(TvKey.UP) }
        RoundKey(Icons.Rounded.KeyboardArrowDown, stringResource(Res.string.tvlink_down), 76, Modifier.align(Alignment.BottomCenter)) { actions.press(TvKey.DOWN) }
        RoundKey(Icons.Rounded.KeyboardArrowLeft, stringResource(Res.string.tvlink_left), 76, Modifier.align(Alignment.CenterStart)) { actions.press(TvKey.LEFT) }
        RoundKey(Icons.Rounded.KeyboardArrowRight, stringResource(Res.string.tvlink_right), 76, Modifier.align(Alignment.CenterEnd)) { actions.press(TvKey.RIGHT) }
        val haptics = LocalHapticFeedback.current
        Box(
            Modifier.align(Alignment.Center).size(80.dp).clip(CircleShape).background(colors.accent)
                .clickable(role = Role.Button) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); actions.press(TvKey.OK) },
            Alignment.Center,
        ) { TicketTitle(stringResource(Res.string.tvlink_ok), 26.sp, color = colors.onAccent) }
    }
}

@Composable
private fun RoundKey(
    icon: ImageVector, description: String, size: Int, modifier: Modifier = Modifier, filled: Boolean = false, accent: Boolean = false, onClick: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val haptics = LocalHapticFeedback.current
    Box(
        modifier.size(size.dp).clip(CircleShape).background(if (accent) colors.accent else if (filled) colors.surfaceCard else Color.Transparent)
            .clickable(role = Role.Button) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
        Alignment.Center,
    ) { Icon(icon, description, Modifier.size((size * 0.52f).dp), tint = if (accent) colors.onAccent else colors.textPrimary) }
}
