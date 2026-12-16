package com.heksas.skonis.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class CloudCredentials(context: Context) {
    private val preferences = context.getSharedPreferences("cloud_account", Context.MODE_PRIVATE)
    val accountId get() = preferences.getString("account", null)
    val email get() = preferences.getString("email", null)
    var cloudMode: Boolean
        get() = preferences.getBoolean("cloud", false)
        set(value) { check(preferences.edit().putBoolean("cloud", value).commit()) }

    fun save(session: CloudSession) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(session.accountId.toByteArray())
        val encrypted = cipher.doFinal(session.refreshToken.toByteArray())
        check(preferences.edit().putString("account", session.accountId).putString("email", session.email)
            .putString("token", Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)).commit())
    }

    fun refreshToken(): String? {
        val account = accountId ?: return null
        val encrypted = preferences.getString("token", null) ?: return null
        val bytes = Base64.decode(encrypted, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        cipher.updateAAD(account.toByteArray())
        return cipher.doFinal(bytes.copyOfRange(12, bytes.size)).decodeToString()
    }

    fun clear() { check(preferences.edit().clear().commit()) }

    private fun key(): SecretKey {
        val alias = "skonis_cloud_session"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }
}
