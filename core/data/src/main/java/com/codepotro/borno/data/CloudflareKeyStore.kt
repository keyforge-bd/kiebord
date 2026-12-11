package com.codepotro.borno.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * User's own Cloudflare Account ID + API token, encrypted with an Android Keystore AES-GCM key.
 * Stored only on this phone, never logged, never sent anywhere except as
 * the Authorization header to Cloudflare Workers AI.
 */
object CloudflareKeyStore {
    private const val PREFS = "cloudflare_key_store"
    private const val ALIAS = "kiebord_cloudflare_key"
    private const val KEY_CT = "ct"
    private const val KEY_IV = "iv"
    private const val KEY_ENABLED = "backup_enabled"

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        try {
            (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        } catch (_: Exception) {
            // Invalidated/corrupt entry (e.g. lock-screen change): drop it
            // and mint a fresh key instead of crashing the caller.
            try { ks.deleteEntry(ALIAS) } catch (_: Exception) {}
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    /** Returns false instead of throwing if the Keystore is unavailable. */
    fun save(context: Context, accountId: String, apiToken: String): Boolean = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val ct = cipher.doFinal((accountId.trim()+"\n"+apiToken.trim()).toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
        true
    } catch (_: Exception) {
        false
    }

    fun load(context: Context): Pair<String,String>? = try {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ct = prefs.getString(KEY_CT, null) ?: return null
        val iv = prefs.getString(KEY_IV, null) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE, secretKey(),
            GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
        )
        String(cipher.doFinal(Base64.decode(ct, Base64.NO_WRAP)), Charsets.UTF_8)
            .split("\n", limit=2).takeIf { it.size==2 && it.all(String::isNotBlank) }
            ?.let { it[0] to it[1] }
    } catch (_: javax.crypto.AEADBadTagException) {
        // Ciphertext no longer decrypts (restored backup / invalidated
        // Keystore key): drop it so Settings stops claiming a key is
        // saved while the translator can never use it.
        clear(context)
        null
    } catch (_: javax.crypto.BadPaddingException) {
        clear(context)
        null
    } catch (_: Exception) {
        null
    }

    fun hasKey(context: Context): Boolean = load(context) != null

    /**
     * Backup is OFF by default (user 2026-12-11: Cloudflare slow,
     * on-device better). Saved credentials alone never enable it;
     * only the Settings toggle (or explicitly choosing the
     * Cloudflare-only translator engine) turns the fallback on.
     */
    fun isEnabled(context: Context): Boolean = try {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    } catch (_: Exception) { false }

    fun setEnabled(context: Context, enabled: Boolean) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_ENABLED, enabled).apply()
        } catch (_: Exception) {}
    }

    fun clear(context: Context) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        } catch (_: Exception) {}
    }
}
