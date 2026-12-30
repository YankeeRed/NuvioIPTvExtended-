package com.nuvio.app.features.backup

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.experimental.xor

internal actual object BackupLock {
    private const val ROUNDS = 210_000
    private const val IV_BYTES = 12
    /** More than any real backup: a broken file mustn't fill the memory. */
    private const val MOST_BYTES = 96 * 1024 * 1024
    private val random = SecureRandom()

    actual val available: Boolean = true

    actual fun pack(text: String): String = encode(zip(text))

    actual fun unpack(packed: String): String? = runCatching { unzip(decode(packed)) }.getOrNull()

    actual fun newSalt(): String = encode(ByteArray(16).also(random::nextBytes))

    // PBKDF2 with SHA-256, which Android itself only has from version 8 on. One block is the 32 bytes of the key.
    actual fun keyFrom(password: String, salt: String): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(password.toByteArray(), "HmacSHA256")) }
        var round = mac.doFinal(decode(salt) + byteArrayOf(0, 0, 0, 1))
        val key = round.copyOf()
        repeat(ROUNDS - 1) {
            round = mac.doFinal(round)
            for (i in key.indices) key[i] = key[i] xor round[i]
        }
        return encode(key)
    }

    actual fun lock(text: String, key: String): String {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        return encode(iv + cipher(Cipher.ENCRYPT_MODE, key, iv).doFinal(zip(text)))
    }

    actual fun unlock(locked: String, key: String): String? = runCatching {
        val bytes = decode(locked)
        unzip(cipher(Cipher.DECRYPT_MODE, key, bytes.copyOf(IV_BYTES)).doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }.getOrNull()

    private fun cipher(mode: Int, key: String, iv: ByteArray): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(decode(key), "AES"), GCMParameterSpec(128, iv))
        updateAAD(PhoneBackup.KIND.toByteArray())
    }

    private fun zip(text: String): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray()) } }.toByteArray()

    private fun unzip(bytes: ByteArray): String = GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            require(out.size() <= MOST_BYTES)
        }
        out.toByteArray().toString(Charsets.UTF_8)
    }

    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(text: String): ByteArray = Base64.decode(text, Base64.NO_WRAP)
}
