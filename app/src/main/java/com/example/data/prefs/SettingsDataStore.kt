package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AccentPreset
import com.example.core.model.AppLanguage
import com.example.core.model.AppSettings
import com.example.core.model.FontScalePreset
import com.example.core.model.ThemeMode
import com.example.core.model.UiDensity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.homaDataStore: DataStore<Preferences> by preferencesDataStore(name = "homa_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent")
        val FONT_SCALE = stringPreferencesKey("font_scale")
        val DENSITY = stringPreferencesKey("density")
        val GLOBAL_SYSTEM_PROMPT = stringPreferencesKey("global_system_prompt")
        val PREFERRED_RESPONSE_LANG = stringPreferencesKey("preferred_response_lang")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val DEFAULT_CONNECTION_ID = stringPreferencesKey("default_connection_id")
        val DEFAULT_MODEL_ID = stringPreferencesKey("default_model_id")
        val OPEN_LAST_CHAT = booleanPreferencesKey("open_last_chat")
        val AUTO_TITLE = booleanPreferencesKey("auto_title")
        val STREAM_RESPONSES = booleanPreferencesKey("stream_responses")
        val VAULT_PASSPHRASE_ENABLED = booleanPreferencesKey("vault_passphrase_enabled")
        val VAULT_SALT = stringPreferencesKey("vault_salt")
        val VAULT_VERIFIER = stringPreferencesKey("vault_verifier")
    }

    val settingsFlow: Flow<AppSettings> = context.homaDataStore.data.map { prefs ->
        AppSettings(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE]),
            accentPreset = AccentPreset.fromId(prefs[Keys.ACCENT]),
            fontScale = FontScalePreset.fromId(prefs[Keys.FONT_SCALE]),
            density = UiDensity.fromId(prefs[Keys.DENSITY]),
            globalSystemPrompt = prefs[Keys.GLOBAL_SYSTEM_PROMPT] ?: "",
            preferredResponseLanguage = prefs[Keys.PREFERRED_RESPONSE_LANG] ?: "",
            responseStyle = prefs[Keys.RESPONSE_STYLE] ?: "balanced",
            defaultConnectionId = prefs[Keys.DEFAULT_CONNECTION_ID],
            defaultModelId = prefs[Keys.DEFAULT_MODEL_ID],
            openLastConversationOnStartup = prefs[Keys.OPEN_LAST_CHAT] ?: true,
            autoGenerateTitles = prefs[Keys.AUTO_TITLE] ?: true,
            streamResponses = prefs[Keys.STREAM_RESPONSES] ?: true,
            vaultPassphraseEnabled = prefs[Keys.VAULT_PASSPHRASE_ENABLED] ?: false
        )
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.homaDataStore.edit { prefs ->
            val current = AppSettings(
                language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
                themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE]),
                accentPreset = AccentPreset.fromId(prefs[Keys.ACCENT]),
                fontScale = FontScalePreset.fromId(prefs[Keys.FONT_SCALE]),
                density = UiDensity.fromId(prefs[Keys.DENSITY]),
                globalSystemPrompt = prefs[Keys.GLOBAL_SYSTEM_PROMPT] ?: "",
                preferredResponseLanguage = prefs[Keys.PREFERRED_RESPONSE_LANG] ?: "",
                responseStyle = prefs[Keys.RESPONSE_STYLE] ?: "balanced",
                defaultConnectionId = prefs[Keys.DEFAULT_CONNECTION_ID],
                defaultModelId = prefs[Keys.DEFAULT_MODEL_ID],
                openLastConversationOnStartup = prefs[Keys.OPEN_LAST_CHAT] ?: true,
                autoGenerateTitles = prefs[Keys.AUTO_TITLE] ?: true,
                streamResponses = prefs[Keys.STREAM_RESPONSES] ?: true,
                vaultPassphraseEnabled = prefs[Keys.VAULT_PASSPHRASE_ENABLED] ?: false
            )
            val next = transform(current)
            prefs[Keys.LANGUAGE] = next.language.code
            prefs[Keys.THEME_MODE] = next.themeMode.id
            prefs[Keys.ACCENT] = next.accentPreset.id
            prefs[Keys.FONT_SCALE] = next.fontScale.id
            prefs[Keys.DENSITY] = next.density.id
            prefs[Keys.GLOBAL_SYSTEM_PROMPT] = next.globalSystemPrompt
            prefs[Keys.PREFERRED_RESPONSE_LANG] = next.preferredResponseLanguage
            prefs[Keys.RESPONSE_STYLE] = next.responseStyle
            if (next.defaultConnectionId != null) {
                prefs[Keys.DEFAULT_CONNECTION_ID] = next.defaultConnectionId
            } else {
                prefs.remove(Keys.DEFAULT_CONNECTION_ID)
            }
            if (next.defaultModelId != null) {
                prefs[Keys.DEFAULT_MODEL_ID] = next.defaultModelId
            } else {
                prefs.remove(Keys.DEFAULT_MODEL_ID)
            }
            prefs[Keys.OPEN_LAST_CHAT] = next.openLastConversationOnStartup
            prefs[Keys.AUTO_TITLE] = next.autoGenerateTitles
            prefs[Keys.STREAM_RESPONSES] = next.streamResponses
            prefs[Keys.VAULT_PASSPHRASE_ENABLED] = next.vaultPassphraseEnabled
        }
    }

    suspend fun saveVaultCredentials(saltB64: String, verifierCipher: String) {
        context.homaDataStore.edit { prefs ->
            prefs[Keys.VAULT_PASSPHRASE_ENABLED] = true
            prefs[Keys.VAULT_SALT] = saltB64
            prefs[Keys.VAULT_VERIFIER] = verifierCipher
        }
    }

    suspend fun clearVaultPassphrase() {
        context.homaDataStore.edit { prefs ->
            prefs[Keys.VAULT_PASSPHRASE_ENABLED] = false
            prefs.remove(Keys.VAULT_SALT)
            prefs.remove(Keys.VAULT_VERIFIER)
        }
    }

    suspend fun getVaultCredentials(): Pair<String, String>? {
        val prefs = context.homaDataStore.data.first()
        val salt = prefs[Keys.VAULT_SALT] ?: return null
        val verifier = prefs[Keys.VAULT_VERIFIER] ?: return null
        return salt to verifier
    }

    suspend fun resetAll() {
        context.homaDataStore.edit { it.clear() }
    }
}
