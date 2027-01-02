package com.nuvio.app.tv.link

import com.nuvio.app.features.backup.BackupLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/** Lines of text to the other device and back. */
internal interface TvLinkSocket {
    suspend fun send(line: String)

    /** Null when the other side is gone. */
    suspend fun receive(): String?
    fun close()
}

@Serializable
private data class PhoneGreeting(val version: Int, val key: String, val id: String, val pairing: Boolean)

@Serializable
private data class TvGreeting(val key: String = "", val salt: String = "", val id: String = "", val refused: Boolean = false)

/** The code on the TV: eight letters and digits that can't be mixed up. */
internal object TvLinkCode {
    private const val LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 8

    fun make(random: kotlin.random.Random): String = (1..LENGTH).map { LETTERS[random.nextInt(LETTERS.length)] }.joinToString("")
    fun clean(typed: String): String = typed.uppercase().filter { it in LETTERS }.take(LENGTH)
    fun shown(code: String): String = code.chunked(4).joinToString(" ")
}

internal enum class TvLinkRefusal { UNREACHABLE, WRONG_CODE, FORGOTTEN }

internal class TvLinkException(val reason: TvLinkRefusal) : Exception(reason.name)

/** What both keep after pairing, to know each other by. */
internal data class TvLinkBond(val otherId: String, val key: String)

/** A phone that came in; [paired] when it did with the code just now. */
internal class TvLinkGuest(val session: TvLinkSession, val name: String, val paired: Boolean)

/**
 * The line between phone and TV, locked both ways. Both make a fresh key for every connection, mixed with the code from
 * the screen or with the key from the last time, so nobody else on the Wi-Fi can listen or press buttons.
 */
internal class TvLinkSession private constructor(
    private val socket: TvLinkSocket, private val sendKey: String, private val receiveKey: String, val bond: TvLinkBond,
) {
    private val sending = Mutex()
    private var sent = 0L
    private var received = 0L

    suspend fun send(message: TvLinkMessage) = sending.withLock {
        socket.send(BackupLock.lock("${sent++} ${tvLinkJson.encodeToString(TvLinkMessage.serializer(), message)}", sendKey))
    }

    /** Null when it is over: the other side left, or a line wasn't from them or came twice. */
    suspend fun receive(): TvLinkMessage? {
        while (true) {
            val line = socket.receive() ?: return null
            val text = BackupLock.unlock(line, receiveKey) ?: return null
            if (text.substringBefore(' ') != "${received++}") return null
            // Something only a newer version knows is passed over.
            runCatching { tvLinkJson.decodeFromString(TvLinkMessage.serializer(), text.substringAfter(' ')) }.getOrNull()?.let { return it }
        }
    }

    fun close() = socket.close()

    companion object {
        private const val VERSION = 1
        private const val MOST_WAIT_MS = 12_000L

        /** [code] the first time, later [known] from that. */
        suspend fun fromPhone(socket: TvLinkSocket, id: String, name: String, code: String?, known: String?): Pair<TvLinkSession, TvLinkMessage.Status> {
            val own = TvLinkCrypto.newKey()
            val hello = tvLinkJson.encodeToString(PhoneGreeting(VERSION, own.public, id, code != null))
            socket.send(hello)
            val answer = withTimeoutOrNull(MOST_WAIT_MS) { socket.receive() } ?: throw TvLinkException(TvLinkRefusal.UNREACHABLE)
            val tv = runCatching { tvLinkJson.decodeFromString<TvGreeting>(answer) }.getOrNull() ?: throw TvLinkException(TvLinkRefusal.UNREACHABLE)
            val refusal = TvLinkException(if (code != null) TvLinkRefusal.WRONG_CODE else TvLinkRefusal.FORGOTTEN)
            if (tv.refused) throw refusal
            val base = if (code != null) BackupLock.keyFrom(TvLinkCode.clean(code), tv.salt) else known ?: throw refusal
            val session = session(socket, base, own.agree(tv.key), hello, answer, phone = true, otherId = tv.id)
            session.send(TvLinkMessage.Hello(name))
            val status = withTimeoutOrNull(MOST_WAIT_MS) { session.receive() } as? TvLinkMessage.Status ?: throw refusal
            return session to status
        }

        /** [code] is asked for only when a phone wants to pair; null for no. [onWrong] hears of a wrong one. */
        suspend fun fromTv(
            socket: TvLinkSocket, id: String, code: () -> String?, known: (String) -> String?, onWrong: () -> Unit,
        ): TvLinkGuest? {
            val hello = withTimeoutOrNull(MOST_WAIT_MS) { socket.receive() } ?: return null
            val phone = runCatching { tvLinkJson.decodeFromString<PhoneGreeting>(hello) }.getOrNull() ?: return null
            val asked = if (phone.pairing) code() else known(phone.id)
            if (asked == null || phone.version != VERSION || phone.id.length !in 8..64) {
                socket.send(tvLinkJson.encodeToString(TvGreeting(refused = true)))
                return null
            }
            val own = TvLinkCrypto.newKey()
            val salt = BackupLock.newSalt()
            val answer = tvLinkJson.encodeToString(TvGreeting(own.public, salt, id))
            val shared = runCatching { own.agree(phone.key) }.getOrNull() ?: return null
            socket.send(answer)
            val base = if (phone.pairing) BackupLock.keyFrom(asked, salt) else asked
            val session = session(socket, base, shared, hello, answer, phone = false, otherId = phone.id)
            val first = withTimeoutOrNull(MOST_WAIT_MS) { session.receive() } as? TvLinkMessage.Hello
            if (first == null) {
                if (phone.pairing) onWrong()
                return null
            }
            return TvLinkGuest(session, first.phone.take(60), phone.pairing)
        }

        private fun session(socket: TvLinkSocket, base: String, shared: String, hello: String, answer: String, phone: Boolean, otherId: String): TvLinkSession {
            val key = TvLinkCrypto.mix(base, "$shared|$hello|$answer")
            val toTv = TvLinkCrypto.mix(key, "to the tv")
            val toPhone = TvLinkCrypto.mix(key, "to the phone")
            return TvLinkSession(socket, if (phone) toTv else toPhone, if (phone) toPhone else toTv, TvLinkBond(otherId, TvLinkCrypto.mix(key, "next time")))
        }
    }
}

internal interface TvLinkKey {
    val public: String

    /** The same on both sides, and for nobody else. */
    fun agree(otherPublic: String): String
}

internal expect object TvLinkCrypto {
    fun newKey(): TvLinkKey
    fun mix(key: String, text: String): String
    fun random(): kotlin.random.Random
}

/** A TV found on the Wi-Fi. */
internal data class TvLinkPlace(val id: String, val name: String, val host: String, val port: Int)

internal expect object TvLinkNet {
    val available: Boolean
    val deviceName: String

    /** On the TV: lets phones find it and hands over each one that comes, until cancelled. */
    suspend fun serve(id: String, name: String, onPhone: suspend (TvLinkSocket) -> Unit)

    /** On the phone: the TVs on the same Wi-Fi, as they come and go. */
    fun find(): kotlinx.coroutines.flow.Flow<List<TvLinkPlace>>
    suspend fun connect(host: String, port: Int): TvLinkSocket

    /** This device's own address on the Wi-Fi, for when the phone can't find it. */
    fun address(): String?
    fun load(name: String): String?
    fun save(name: String, text: String?)
}

internal const val TV_LINK_PORT = 47215
