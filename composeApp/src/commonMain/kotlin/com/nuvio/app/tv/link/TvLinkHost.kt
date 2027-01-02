package com.nuvio.app.tv.link

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.auth.DeviceLinkAuthRepository
import com.nuvio.app.core.auth.DeviceLinkAuthState
import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.features.auth.ServerConnectionController
import com.nuvio.app.features.setup.FirstStart
import com.nuvio.app.features.setup.FirstStep
import com.nuvio.app.tv.TvMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/** A device known from pairing. */
@Serializable
internal data class TvLinkFriend(val id: String, val name: String, val key: String, val host: String? = null, val port: Int = TV_LINK_PORT)

/** What a phone may press and type on this TV. Set by the platform. */
internal interface TvLinkHands {
    fun press(key: TvKey)
    fun field(): Field?
    fun type(text: String, done: Boolean)
}

/** What the full player tells of itself, and what a phone wants of it. */
internal object TvLinkPlayer {
    val now = MutableStateFlow<Playing?>(null)
    private val _seeks = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val seeks: SharedFlow<Long> = _seeks.asSharedFlow()
    fun seek(positionMs: Long) { _seeks.tryEmit(positionMs) }

    /** The audio and subtitles picked on the phone, for the video with this link or torrent. */
    private var tracks: Pair<String, TvTracks>? = null
    fun keep(source: String, tracks: TvTracks?) { this.tracks = tracks?.let { source to it } }
    fun take(source: String): TvTracks? = tracks?.takeIf { it.first == source }?.second?.also { tracks = null }
}

/** Something a phone wants played. [answer] says whether it opened. */
internal class TvLinkWish(val video: TvVideo?, val title: TvTitle?) { val answer = CompletableDeferred<Boolean>() }

internal data class TvLinkHostState(
    /** The code on the screen while a phone may pair; null otherwise. */
    val code: String? = null,
    val friends: List<TvLinkFriend> = emptyList(),
    val connected: Set<String> = emptySet(),
    /** The phone that just paired, until the window closes. */
    val paired: String? = null,
)

/** The TV's side: lets paired phones play videos here and be the remote. */
internal object TvLinkHost {
    private const val CODE_MS = 10 * 60_000L
    private const val MOST_WRONG = 5
    private const val SAVED = "phones"
    private const val OWN_ID = "id"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(TvLinkHostState())
    val state: StateFlow<TvLinkHostState> = _state.asStateFlow()
    private var serving: Job? = null
    /** A TV is there for phones all the time, a phone only while it shows the code. */
    private var always = false
    private var codeEnds: Job? = null
    private var wrong = 0
    var hands: TvLinkHands? = null

    private val _wishes = MutableSharedFlow<TvLinkWish>()
    val wishes: SharedFlow<TvLinkWish> = _wishes.asSharedFlow()

    fun start(always: Boolean = true) {
        this.always = always
        if (!TvLinkNet.available || serving?.isActive == true) return
        _state.update { it.copy(friends = loadFriends(SAVED)) }
        serving = scope.launch { TvLinkNet.serve(ownId(), TvLinkNet.deviceName, ::onPhone) }
    }

    fun stop() {
        always = false
        serving?.cancel()
        serving = null
        hideCode()
    }

    fun showCode() {
        wrong = 0
        if (serving?.isActive != true) start(always = false)
        _state.update { it.copy(code = TvLinkCode.make(TvLinkCrypto.random()), paired = null) }
        codeEnds?.cancel()
        codeEnds = scope.launch { delay(CODE_MS); _state.update { it.copy(code = null) } }
    }

    fun hideCode() {
        codeEnds?.cancel()
        _state.update { it.copy(code = null, paired = null) }
        if (!always && serving != null) { serving?.cancel(); serving = null }
    }

    /** The note that it worked goes by itself. Another code meanwhile stays. */
    fun hidePaired() { if (_state.value.code == null) _state.update { it.copy(paired = null) } }

    fun forget(id: String) {
        _state.update { state -> state.copy(friends = state.friends.filter { it.id != id }) }
        saveFriends(SAVED, _state.value.friends)
    }

    internal suspend fun onPhone(socket: TvLinkSocket) {
        val usedCode = _state.value.code
        val guest = TvLinkSession.fromTv(
            socket, ownId(), code = { _state.value.code }, known = { id -> _state.value.friends.firstOrNull { it.id == id }?.key },
            // After a few wrong guesses there is another code.
            onWrong = { if (++wrong >= MOST_WRONG && _state.value.code == usedCode) showCode() },
        ) ?: return
        val session = guest.session
        val name = guest.name
        val id = session.bond.otherId
        if (guest.paired) {
            _state.update { it.copy(friends = it.friends.filter { old -> old.id != id } + TvLinkFriend(id, name, session.bond.key), code = null, paired = name) }
            codeEnds?.cancel()
            saveFriends(SAVED, _state.value.friends)
        }
        _state.update { it.copy(connected = it.connected + id) }
        try {
            coroutineScope {
                val telling = launch {
                    var last: TvLinkMessage.Status? = null
                    var quiet = 0
                    while (true) {
                        if (_state.value.friends.none { it.id == id }) {
                            session.send(TvLinkMessage.Forget)
                            session.close()
                            break
                        }
                        // Said again now and then, so that the phone notices when the TV is gone.
                        val status = status()
                        if (status != last || quiet >= 12) { session.send(status); last = status; quiet = 0 } else quiet++
                        delay(500)
                    }
                }
                val pieces = TvLinkCopies.Pieces()
                while (true) when (val message = session.receive() ?: break) {
                    is TvLinkMessage.Forget -> { forget(id); break }
                    is TvLinkMessage.Play -> launch { session.send(TvLinkMessage.Started(message.id, wish(TvLinkWish(message.video, null)))) }
                    is TvLinkMessage.Open -> launch { session.send(TvLinkMessage.Started(message.id, wish(TvLinkWish(null, message.title)))) }
                    is TvLinkMessage.Key -> withContext(Dispatchers.Main) { hands?.press(message.key) }
                    is TvLinkMessage.Text -> withContext(Dispatchers.Main) { hands?.type(message.text, message.done) }
                    is TvLinkMessage.Seek -> TvLinkPlayer.seek(message.positionMs)
                    is TvLinkMessage.Copy -> pieces.add(message)?.let { session.send(TvLinkMessage.Copied(it)) }
                    is TvLinkMessage.Server -> launch { session.send(TvLinkMessage.SignIn(signInCode(message.address))) }
                    else -> Unit
                }
                telling.cancel()
            }
        } catch (gone: kotlinx.coroutines.CancellationException) {
            throw gone
        } catch (_: Exception) {
            // The phone left in the middle of it.
        } finally {
            _state.update { it.copy(connected = it.connected - id) }
            session.close()
        }
    }

    private suspend fun status(): TvLinkMessage.Status = withContext(Dispatchers.Main) {
        TvLinkMessage.Status(
            tv = TvLinkNet.deviceName, isTv = TvMode.on, signedIn = AuthRepository.state.value is AuthState.Authenticated,
            canPlay = _wishes.subscriptionCount.value > 0, playing = TvLinkPlayer.now.value, field = hands?.field(),
            fresh = FirstStart.step.value == FirstStep.COPY,
        )
    }

    private suspend fun wish(wish: TvLinkWish): Boolean {
        if (_wishes.subscriptionCount.value == 0) return false
        _wishes.emit(wish)
        return withTimeoutOrNull(20_000) { wish.answer.await() } == true
    }

    /** Goes to the phone's server and asks it for a sign-in code. Null when that doesn't work, or nobody has to sign in. */
    private suspend fun signInCode(address: String?): String? {
        if (AuthRepository.state.value is AuthState.Authenticated) return null
        val active = ServerConfigurationRepository.active.value
        if (if (address == null) active.isCustom else active.discoveryUrl != address) {
            if (address == null) ServerConnectionController.useOfficial() else {
                ServerConnectionController.resetDiscovery()
                ServerConnectionController.discover(address)
                val found = withTimeoutOrNull(20_000) { ServerConnectionController.state.first { !it.isDiscovering && (it.discoveredServer != null || it.failure != null) } }
                if (found?.discoveredServer == null) return null
                ServerConnectionController.connectDiscovered()
            }
            withTimeoutOrNull(20_000) {
                ServerConfigurationRepository.active.first { if (address == null) !it.isCustom else it.discoveryUrl == address }
                ServerConnectionController.state.first { !it.isSwitching }
            } ?: return null
            // The sign-in page starts over with the new server.
            delay(1_500)
        }
        if (!ServerConfigurationRepository.active.value.capabilities.tvLogin) return null
        repeat(2) {
            if (DeviceLinkAuthRepository.state.value is DeviceLinkAuthState.Failed) DeviceLinkAuthRepository.cancel()
            DeviceLinkAuthRepository.start()
            val waiting = withTimeoutOrNull(12_000) {
                DeviceLinkAuthRepository.state.first { it is DeviceLinkAuthState.Waiting || it is DeviceLinkAuthState.Failed }
            }
            if (waiting is DeviceLinkAuthState.Waiting) return waiting.code
            DeviceLinkAuthRepository.cancel()
        }
        return null
    }

    private fun ownId() = tvLinkOwnId(OWN_ID)
}

internal fun tvLinkOwnId(name: String): String = TvLinkNet.load(name) ?: TvLinkCode.run { make(TvLinkCrypto.random()) + make(TvLinkCrypto.random()) }.also { TvLinkNet.save(name, it) }

internal fun loadFriends(name: String): List<TvLinkFriend> =
    TvLinkNet.load(name)?.let { text -> runCatching { tvLinkJson.decodeFromString<List<TvLinkFriend>>(text) }.getOrNull() }.orEmpty()

internal fun saveFriends(name: String, friends: List<TvLinkFriend>) = TvLinkNet.save(name, tvLinkJson.encodeToString(friends))
