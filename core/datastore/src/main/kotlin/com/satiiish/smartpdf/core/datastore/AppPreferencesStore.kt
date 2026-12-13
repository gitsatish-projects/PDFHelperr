package com.satiiish.smartpdf.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.appPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "pdfhelperr_prefs")

@Singleton
class AppPreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.appPreferencesDataStore

    val themeMode: Flow<String> = dataStore.data.map { prefs ->
        prefs[KEY_THEME_MODE] ?: "SYSTEM"
    }

    val adsEnabledConfig: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_ADS_ENABLED] ?: true
    }

    val interstitialCooldownSeconds: Flow<Int> = dataStore.data.map { prefs ->
        prefs[KEY_INTERSTITIAL_COOLDOWN] ?: 180
    }

    val lastInterstitialShownMillis: Flow<Long> = dataStore.data.map { prefs ->
        prefs[KEY_LAST_INTERSTITIAL_MILLIS] ?: 0L
    }

    val privacyPolicyUrl: Flow<String> = dataStore.data.map { prefs ->
        prefs[KEY_PRIVACY_POLICY_URL] ?: DEFAULT_PRIVACY_POLICY_URL
    }

    val supportUrl: Flow<String> = dataStore.data.map { prefs ->
        prefs[KEY_SUPPORT_URL] ?: DEFAULT_SUPPORT_URL
    }

    suspend fun setThemeMode(mode: String) {
        dataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    suspend fun getOrCreateInstallationId(): String {
        val existing = dataStore.data.first()[KEY_INSTALLATION_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        dataStore.edit { prefs ->
            if (prefs[KEY_INSTALLATION_ID].isNullOrBlank()) {
                prefs[KEY_INSTALLATION_ID] = generated
            }
        }
        return dataStore.data.first()[KEY_INSTALLATION_ID] ?: generated
    }

    suspend fun updateRemoteConfig(
        adsEnabled: Boolean,
        interstitialCooldownSeconds: Int,
        privacyPolicyUrl: String,
        supportUrl: String
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_ADS_ENABLED] = adsEnabled
            prefs[KEY_INTERSTITIAL_COOLDOWN] = interstitialCooldownSeconds
            prefs[KEY_PRIVACY_POLICY_URL] = privacyPolicyUrl
            prefs[KEY_SUPPORT_URL] = supportUrl
        }
    }

    suspend fun recordInterstitialShown(nowMillis: Long) {
        dataStore.edit { it[KEY_LAST_INTERSTITIAL_MILLIS] = nowMillis }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_INSTALLATION_ID = stringPreferencesKey("installation_id")
        private val KEY_ADS_ENABLED = booleanPreferencesKey("ads_enabled")
        private val KEY_INTERSTITIAL_COOLDOWN = intPreferencesKey("interstitial_cooldown_seconds")
        private val KEY_LAST_INTERSTITIAL_MILLIS = longPreferencesKey("last_interstitial_shown_millis")
        private val KEY_PRIVACY_POLICY_URL = stringPreferencesKey("privacy_policy_url")
        private val KEY_SUPPORT_URL = stringPreferencesKey("support_url")

        const val DEFAULT_PRIVACY_POLICY_URL = "https://gitsatish-projects.github.io/PDFHelperr/privacy-policy.html"
        const val DEFAULT_SUPPORT_URL = "https://gitsatish-projects.github.io/PDFHelperr/support.html"
    }
}
