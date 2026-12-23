package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.ResponseStyle
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chat_lufash_prefs")

class PreferencesManager(private val context: Context) {

    private object Keys {
        val GUEST_SESSION_ID = stringPreferencesKey("guest_session_id")
        val GUEST_MODE_ACTIVE = booleanPreferencesKey("guest_mode_active")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val PERSONALIZATION = stringPreferencesKey("personalization")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val CHAT_HISTORY_ENABLED = booleanPreferencesKey("chat_history_enabled")
        val VOICE_AUTO_SPEAK = booleanPreferencesKey("voice_auto_speak")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val NORMAL_MEMORY_ENABLED = booleanPreferencesKey("normal_memory_enabled")
        val GF_MEMORY_ENABLED = booleanPreferencesKey("gf_memory_enabled")
        val GF_ADULT_CONFIRMED = booleanPreferencesKey("gf_adult_confirmed")
        val QUOTA_HOUR_START = androidx.datastore.preferences.core.longPreferencesKey("quota_hour_start")
        val QUOTA_HOUR_COUNT = androidx.datastore.preferences.core.intPreferencesKey("quota_hour_count")
        val QUOTA_DAY_START = androidx.datastore.preferences.core.longPreferencesKey("quota_day_start")
        val QUOTA_DAY_COUNT = androidx.datastore.preferences.core.intPreferencesKey("quota_day_count")
    }

    val guestSessionId: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.GUEST_SESSION_ID]
    }

    val guestModeActive: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.GUEST_MODE_ACTIVE] ?: false
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = ThemeMode.fromString(prefs[Keys.THEME_MODE]),
            language = prefs[Keys.LANGUAGE] ?: "English",
            personalization = prefs[Keys.PERSONALIZATION] ?: "",
            responseStyle = ResponseStyle.fromString(prefs[Keys.RESPONSE_STYLE]),
            chatHistoryEnabled = prefs[Keys.CHAT_HISTORY_ENABLED] ?: true,
            voiceAutoSpeak = prefs[Keys.VOICE_AUTO_SPEAK] ?: true,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f
        )
    }

    suspend fun getOrCreateGuestSessionId(): String {
        val current = context.dataStore.data.first()[Keys.GUEST_SESSION_ID]
        if (!current.isNullOrBlank()) return current
        val newId = "guest_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        context.dataStore.edit { prefs ->
            prefs[Keys.GUEST_SESSION_ID] = newId
        }
        return newId
    }

    suspend fun setGuestModeActive(active: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.GUEST_MODE_ACTIVE] = active
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun updateLanguage(language: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language
        }
    }

    suspend fun updatePersonalization(instructions: String, style: ResponseStyle) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PERSONALIZATION] = instructions.trim().take(2000)
            prefs[Keys.RESPONSE_STYLE] = style.name
        }
    }

    suspend fun updateChatHistoryEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CHAT_HISTORY_ENABLED] = enabled
        }
    }

    suspend fun updateVoiceAutoSpeak(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.VOICE_AUTO_SPEAK] = enabled
        }
    }

    suspend fun updateSpeechRate(rate: Float) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.8f)
        }
    }

    // --- GF MODE Profile Persistence (works for both Guest & Google accounts) ---

    private val gfNameKey = stringPreferencesKey("gf_profile_name")
    private val gfNicknameKey = stringPreferencesKey("gf_profile_user_nickname")
    private val gfPhotoPathKey = stringPreferencesKey("gf_profile_photo_path")

    val gfProfile: Flow<com.example.data.model.GfProfile?> = context.dataStore.data.map { prefs ->
        val name = prefs[gfNameKey]?.trim().orEmpty()
        val nickname = prefs[gfNicknameKey]?.trim().orEmpty()
        val photoPath = prefs[gfPhotoPathKey]?.trim().orEmpty()
        if (name.isNotBlank() && nickname.isNotBlank() && photoPath.isNotBlank()) {
            val file = java.io.File(photoPath)
            if (file.exists()) {
                com.example.data.model.GfProfile(
                    name = name,
                    userNickname = nickname,
                    photoPath = photoPath
                )
            } else {
                null
            }
        } else {
            null
        }
    }

    suspend fun saveGfProfile(
        name: String,
        userNickname: String,
        photoUriOrPath: String
    ): com.example.data.model.GfProfile {
        val localPath = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val existingFile = java.io.File(photoUriOrPath)
            if (existingFile.exists() && photoUriOrPath.startsWith(context.filesDir.absolutePath)) {
                photoUriOrPath
            } else {
                val targetFile = java.io.File(context.filesDir, "gf_profile_photo_${System.currentTimeMillis()}.jpg")
                // Remove old GF photo files to avoid stale cache clutter
                context.filesDir.listFiles { f -> f.name.startsWith("gf_profile_photo_") }?.forEach { old ->
                    if (old.absolutePath != targetFile.absolutePath) old.delete()
                }
                val uri = android.net.Uri.parse(photoUriOrPath)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    targetFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: throw IllegalStateException("Could not read selected photo.")
                targetFile.absolutePath
            }
        }
        val cleanName = name.trim().take(60)
        val cleanNickname = userNickname.trim().take(40)
        context.dataStore.edit { prefs ->
            prefs[gfNameKey] = cleanName
            prefs[gfNicknameKey] = cleanNickname
            prefs[gfPhotoPathKey] = localPath
        }
        return com.example.data.model.GfProfile(
            name = cleanName,
            userNickname = cleanNickname,
            photoPath = localPath
        )
    }

    val normalMemoryEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.NORMAL_MEMORY_ENABLED] ?: true
    }

    val gfMemoryEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.GF_MEMORY_ENABLED] ?: true
    }

    val gfAdultConfirmed: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.GF_ADULT_CONFIRMED] ?: false
    }

    val quotaCounters: Flow<com.example.ai.UserSessionManager.QuotaCounters> = context.dataStore.data.map { prefs ->
        com.example.ai.UserSessionManager.QuotaCounters(
            hourWindowStart = prefs[Keys.QUOTA_HOUR_START] ?: 0L,
            hourCount = prefs[Keys.QUOTA_HOUR_COUNT] ?: 0,
            dayWindowStart = prefs[Keys.QUOTA_DAY_START] ?: 0L,
            dayCount = prefs[Keys.QUOTA_DAY_COUNT] ?: 0
        )
    }

    suspend fun updateNormalMemoryEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.NORMAL_MEMORY_ENABLED] = enabled
        }
    }

    suspend fun updateGfMemoryEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.GF_MEMORY_ENABLED] = enabled
        }
    }

    suspend fun updateGfAdultConfirmed(confirmed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.GF_ADULT_CONFIRMED] = confirmed
        }
    }

    suspend fun saveQuotaCounters(hourStart: Long, hourCount: Int, dayStart: Long, dayCount: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.QUOTA_HOUR_START] = hourStart
            prefs[Keys.QUOTA_HOUR_COUNT] = hourCount
            prefs[Keys.QUOTA_DAY_START] = dayStart
            prefs[Keys.QUOTA_DAY_COUNT] = dayCount
        }
    }
}
