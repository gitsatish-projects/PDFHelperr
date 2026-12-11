package com.satiiish.smartpdf.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.charset.StandardCharsets
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecureStorage @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences by lazy {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        EncryptedSharedPreferences.create(
            "pdfhelperr_secure_prefs",
            masterKeyAlias,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveLastVerifiedPurchaseTokenHash(tokenHash: String) {
        prefs.edit().putString(KEY_LAST_TOKEN_HASH, tokenHash).apply()
    }

    fun getLastVerifiedPurchaseTokenHash(): String? = prefs.getString(KEY_LAST_TOKEN_HASH, null)

    fun clearPurchaseSecrets() {
        prefs.edit().remove(KEY_LAST_TOKEN_HASH).apply()
    }

    companion object {
        private const val KEY_LAST_TOKEN_HASH = "last_purchase_token_hash"

        fun computeHmacSha256Hex(secret: String, payload: String): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
            val bytes = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
