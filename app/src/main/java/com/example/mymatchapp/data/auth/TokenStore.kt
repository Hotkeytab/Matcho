package com.example.mymatchapp.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.mymatchapp.data.api.ApiJson
import com.example.mymatchapp.data.api.Tokens
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stocke la paire de jetons chiffrée en AES-GCM avec une clé non exportable du Android Keystore.
 *
 * Les deux secrets sont sérialisés dans un seul blob écrit par commit() : une rotation remplace
 * toujours la paire d'un coup, jamais l'un sans l'autre. Ne jamais journaliser les jetons.
 */
@android.annotation.SuppressLint("ApplySharedPref") // commit() voulu, voir ci-dessus
class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): Tokens? {
        val stored = prefs.getString(KEY_BLOB, null) ?: return null
        return runCatching {
            val (ivPart, dataPart) = stored.split(':', limit = 2)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, decode(ivPart)))
            val json = String(cipher.doFinal(decode(dataPart)), Charsets.UTF_8)
            ApiJson.decodeFromString(Tokens.serializer(), json)
        }.getOrElse {
            // Clé perdue (restauration de sauvegarde, réinstallation) : on repart déconnecté.
            clear()
            null
        }
    }

    fun save(tokens: Tokens) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.doFinal(ApiJson.encodeToString(Tokens.serializer(), tokens).toByteArray(Charsets.UTF_8))
        prefs.edit().putString(KEY_BLOB, encode(cipher.iv) + ":" + encode(data)).commit()
    }

    fun clear() {
        prefs.edit().remove(KEY_BLOB).commit()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(text: String) = Base64.decode(text, Base64.NO_WRAP)

    private companion object {
        const val PREFS = "matcho_session"
        const val KEY_BLOB = "tokens"
        const val KEY_ALIAS = "matcho_tokens_key"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
