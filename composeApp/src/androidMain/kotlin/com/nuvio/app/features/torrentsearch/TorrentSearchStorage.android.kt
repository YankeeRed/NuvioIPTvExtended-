package com.nuvio.app.features.torrentsearch

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypted with a key that stays in the device's keystore. */
internal actual object TorrentSearchStorage {
    private const val KEY_ALIAS = "nuvio_torrent_search_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences("torrent_search", Context.MODE_PRIVATE)
    }

    actual fun load(profileId: Int): String? {
        val stored = preferences?.getString(key(profileId), null) ?: return null
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        cipher.updateAAD(key(profileId).toByteArray())
        return cipher.doFinal(bytes.copyOfRange(12, bytes.size)).toString(Charsets.UTF_8)
    }

    actual fun save(profileId: Int, payload: String?) {
        val editor = preferences?.edit() ?: return
        if (payload == null) {
            editor.remove(key(profileId)).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        cipher.updateAAD(key(profileId).toByteArray())
        val bytes = cipher.iv + cipher.doFinal(payload.toByteArray())
        editor.putString(key(profileId), Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }

    actual fun clear() {
        preferences?.edit()?.clear()?.apply()
    }

    private fun key(profileId: Int) = "profile_$profileId"

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }
}
