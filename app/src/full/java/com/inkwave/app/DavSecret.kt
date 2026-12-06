package com.inkwave.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The saved cloud login. The password is locked with a key that never leaves the phone's secure storage. */
object DavSecret {
    private const val ALIAS = "inkwave_dav_key"

    class Config(val url: String, val user: String, val pass: String)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val ex = ks.getKey(ALIAS, null)
        if (ex is SecretKey) return ex
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return g.generateKey()
    }

    private fun enc(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    private fun dec(s: String): String? = try {
        val iv = Base64.decode(s.substringBefore(':'), Base64.NO_WRAP)
        val ct = Base64.decode(s.substringAfter(':'), Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        String(c.doFinal(ct), Charsets.UTF_8)
    } catch (e: Exception) {
        null
    }

    private fun prefs(c: Context) = c.getSharedPreferences("inkwave_dav", Context.MODE_PRIVATE)

    fun load(c: Context): Config? {
        val p = prefs(c)
        val url = p.getString("url", null) ?: return null
        val user = p.getString("user", null) ?: return null
        val pass = dec(p.getString("pass", null) ?: return null) ?: return null
        return Config(url, user, pass)
    }

    fun save(c: Context, cfg: Config) {
        prefs(c).edit().putString("url", cfg.url).putString("user", cfg.user).putString("pass", enc(cfg.pass)).apply()
    }

    fun clear(c: Context) {
        prefs(c).edit().clear().apply()
    }
}
