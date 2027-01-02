package com.nuvio.app.tv.link

import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.features.backup.PhoneBackups
import com.nuvio.app.features.profiles.ProfileRepository
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What the phone is about to hand over. [video] is asked for at that moment, for the place it is at by then. */
internal class TvLinkPlan(val name: String, val video: (() -> TvVideo?)? = null, val title: TvTitle? = null, val onStarted: () -> Unit = {})

internal enum class TvLinkTrouble { UNREACHABLE, WRONG_CODE, FORGOTTEN, NOT_READY, NOT_STARTED }

internal enum class TvCopy { SENDING, DONE, NOTHING, FAILED }

internal enum class TvSignIn { ASKING, DONE, BY_HAND }

internal data class TvLinkPhoneState(
    val open: Boolean = false,
    val friends: List<TvLinkFriend> = emptyList(),
    val nearby: List<TvLinkPlace> = emptyList(),
    val connecting: Boolean = false,
    /** The TV the phone is connected to. */
    val tv: TvLinkFriend? = null,
    val status: TvLinkMessage.Status? = null,
    val sending: String? = null,
    val trouble: TvLinkTrouble? = null,
    val signIn: TvSignIn? = null,
    val copy: TvCopy? = null,
)

/** The phone's side: finds the TV, hands videos over and is its remote. */
internal object TvLinkPhone {
    private const val SAVED = "tvs"
    private const val LAST = "last"
    private const val OWN_ID = "id"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(TvLinkPhoneState())
    val state: StateFlow<TvLinkPhoneState> = _state.asStateFlow()
    private var session: TvLinkSession? = null
    private var line: Job? = null
    private var finding: Job? = null
    private var plan: TvLinkPlan? = null
    private var planId = 0

    /** Opens the remote, and hands [plan] over as soon as there is a TV. */
    fun open(plan: TvLinkPlan? = null) {
        if (!TvLinkNet.available) return
        this.plan = plan
        val friends = loadFriends(SAVED)
        _state.update { it.copy(open = true, friends = friends, trouble = null, sending = plan?.name) }
        if (finding?.isActive != true) finding = scope.launch {
            TvLinkNet.find().collect { places -> _state.update { it.copy(nearby = places) } }
        }
        if (session != null && _state.value.tv != null) { handOver(); return }
        val last = TvLinkNet.load(LAST)
        (friends.firstOrNull { it.id == last } ?: friends.singleOrNull())?.let(::connect)
    }

    fun close() {
        plan = null
        finding?.cancel()
        finding = null
        line?.cancel()
        session?.close()
        session = null
        _state.value = TvLinkPhoneState()
    }

    fun connect(friend: TvLinkFriend) = start {
        // Where it is now, or else where it was last time.
        val place = _state.value.nearby.firstOrNull { it.id == friend.id }
            ?: friend.host?.let { TvLinkPlace(friend.id, friend.name, it, friend.port) }
        val first = place?.let { runCatching { reach(it, friend, code = null) } }
        when {
            first?.isSuccess == true -> first.getOrThrow()
            (first?.exceptionOrNull() as? TvLinkException)?.reason == TvLinkRefusal.FORGOTTEN -> throw first.exceptionOrNull()!!
            else -> {
                // It may have another address by now.
                val found = withTimeoutOrNull(8_000) { _state.first { s -> s.nearby.any { it.id == friend.id && (it.host != place?.host || it.port != place.port) } } }
                    ?.nearby?.first { it.id == friend.id } ?: throw TvLinkException(TvLinkRefusal.UNREACHABLE)
                reach(found, friend, code = null)
            }
        }
    }

    fun pair(place: TvLinkPlace, code: String) = start { reach(place, null, code) }

    fun forget(friend: TvLinkFriend) {
        val current = session.takeIf { _state.value.tv?.id == friend.id }
        scope.launch {
            if (current != null) { runCatching { current.send(TvLinkMessage.Forget) }; delay(200); disconnect() }
            drop(friend.id)
        }
    }

    private fun drop(id: String) {
        val left = loadFriends(SAVED).filter { it.id != id }
        saveFriends(SAVED, left)
        _state.update { it.copy(friends = left) }
    }

    fun disconnect() {
        line?.cancel()
        session?.close()
        session = null
        _state.update { it.copy(tv = null, status = null, connecting = false, signIn = null, copy = null) }
    }

    fun press(key: TvKey) = tell(TvLinkMessage.Key(key))
    fun seek(positionMs: Long) = tell(TvLinkMessage.Seek(positionMs))
    fun type(text: String, done: Boolean) = tell(TvLinkMessage.Text(text, done))
    /** Back in front: the line may have been lost meanwhile. */
    fun resume() {
        val now = _state.value
        if (now.open && now.tv == null && !now.connecting && now.trouble == TvLinkTrouble.UNREACHABLE) open(plan)
    }

    /** Out of the way; the TV stays within reach while it plays something. */
    fun hide() {
        if (_state.value.tv != null && _state.value.status?.playing != null) {
            plan = null
            _state.update { it.copy(open = false, trouble = null, sending = null) }
        } else close()
    }

    fun dismissTrouble() = _state.update { it.copy(trouble = null) }

    /** Puts the TV on this phone's server and account. */
    fun signTvIn() {
        val server = ServerConfigurationRepository.active.value
        _state.update { it.copy(signIn = TvSignIn.ASKING) }
        tell(TvLinkMessage.Server(server.discoveryUrl.takeIf { server.isCustom }))
    }

    /** Sends this phone's setup along, with the keys and sign-ins. It only adds what isn't there yet. */
    fun copySetup() {
        val to = session ?: return
        if (_state.value.copy == TvCopy.SENDING) return
        _state.update { it.copy(copy = TvCopy.SENDING) }
        scope.launch {
            val packed = try {
                PhoneBackups.copyText(ProfileRepository.activeProfileId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update { it.copy(copy = TvCopy.FAILED) }
                return@launch
            }
            if (packed == null) { _state.update { it.copy(copy = TvCopy.NOTHING) }; return@launch }
            // In their order, so not by tell().
            runCatching { TvLinkCopies.pieces(packed).forEach { to.send(it) } }.onFailure { if (it is CancellationException) throw it else to.close() }
        }
    }

    private fun tell(message: TvLinkMessage) {
        val to = session ?: return
        scope.launch { runCatching { to.send(message) }.onFailure { if (it is CancellationException) throw it else to.close() } }
    }

    private fun start(reach: suspend () -> Pair<TvLinkSession, TvLinkMessage.Status>) {
        line?.cancel()
        session?.close()
        session = null
        _state.update { it.copy(connecting = true, trouble = null, tv = null, status = null, signIn = null, copy = null) }
        line = scope.launch {
            val (session, status) = try {
                reach()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val trouble = when ((error as? TvLinkException)?.reason) {
                    TvLinkRefusal.WRONG_CODE -> TvLinkTrouble.WRONG_CODE
                    TvLinkRefusal.FORGOTTEN -> TvLinkTrouble.FORGOTTEN
                    else -> TvLinkTrouble.UNREACHABLE
                }
                _state.update { it.copy(connecting = false, trouble = trouble) }
                return@launch
            }
            this@TvLinkPhone.session = session
            val friend = TvLinkFriend(session.bond.otherId, status.tv, "")
            _state.update { it.copy(connecting = false, tv = friend, status = status, friends = loadFriends(SAVED)) }
            var forgotten = false
            val here = launch { while (true) { delay(10_000); session.send(TvLinkMessage.Here) } }
            try {
                handOver()
                while (true) when (val message = session.receive() ?: break) {
                    is TvLinkMessage.Status -> {
                        val ready = message.canPlay && _state.value.status?.canPlay == false
                        _state.update { it.copy(status = message, signIn = it.signIn.takeUnless { message.signedIn }) }
                        if (ready) handOver()
                    }
                    is TvLinkMessage.Started -> started(message)
                    is TvLinkMessage.SignIn -> approve(message.code)
                    is TvLinkMessage.Copied -> _state.update { it.copy(copy = if (message.ok) TvCopy.DONE else TvCopy.FAILED) }
                    is TvLinkMessage.Forget -> { forgotten = true; drop(session.bond.otherId); break }
                    else -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The TV left in the middle of it.
            } finally {
                here.cancel()
                session.close()
                if (this@TvLinkPhone.session === session) {
                    this@TvLinkPhone.session = null
                    _state.update { it.copy(tv = null, status = null, signIn = null, copy = null, trouble = when { !it.open -> null; forgotten -> TvLinkTrouble.FORGOTTEN; else -> TvLinkTrouble.UNREACHABLE }) }
                }
            }
        }
    }

    private suspend fun reach(place: TvLinkPlace, friend: TvLinkFriend?, code: String?): Pair<TvLinkSession, TvLinkMessage.Status> {
        val socket = TvLinkNet.connect(place.host, place.port)
        try {
            val (session, status) = TvLinkSession.fromPhone(socket, tvLinkOwnId(OWN_ID), TvLinkNet.deviceName, code, friend?.key)
            val known = TvLinkFriend(session.bond.otherId, status.tv, friend?.key ?: session.bond.key, place.host, place.port)
            if (status.isTv) {
                saveFriends(SAVED, loadFriends(SAVED).filter { it.id != known.id } + known)
                TvLinkNet.save(LAST, known.id)
            }
            return session to status
        } catch (error: Throwable) {
            socket.close()
            throw error
        }
    }

    private fun handOver() {
        val plan = plan ?: return
        // It follows as soon as somebody picked a profile there.
        if (_state.value.status?.canPlay != true) { _state.update { it.copy(trouble = TvLinkTrouble.NOT_READY) }; return }
        planId++
        _state.update { it.copy(sending = plan.name, trouble = null) }
        val id = planId
        scope.launch(Dispatchers.Main) {
            val video = plan.video?.invoke()
            if (video != null) tell(TvLinkMessage.Play(id, video))
            else if (plan.title != null) tell(TvLinkMessage.Open(id, plan.title))
            else _state.update { it.copy(sending = null, trouble = TvLinkTrouble.NOT_STARTED) }
        }
    }

    private suspend fun started(message: TvLinkMessage.Started) {
        if (message.id != planId) return
        val done = plan ?: return
        plan = null
        _state.update { it.copy(sending = null, trouble = if (message.ok) null else TvLinkTrouble.NOT_STARTED) }
        if (message.ok) withContext(Dispatchers.Main) { done.onStarted() }
    }

    /** Says yes to the TV's sign-in on the server this phone is signed in to. */
    private suspend fun approve(code: String?) {
        val clean = code?.filter { it.isLetterOrDigit() }
        val done = clean != null && try {
            SupabaseProvider.client.postgrest.rpc("approve_device_login_session", buildJsonObject { put("p_user_code", clean) })
                .decodeList<Approval>().firstOrNull()?.success == true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
        _state.update { it.copy(signIn = if (done) TvSignIn.DONE else TvSignIn.BY_HAND) }
    }
}

@Serializable
private data class Approval(@SerialName("success") val success: Boolean = false)
