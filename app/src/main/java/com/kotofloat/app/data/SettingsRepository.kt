package com.kotofloat.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kotofloat_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ENGINE_MODE = stringPreferencesKey("engine_mode")
        val BASE_URL = stringPreferencesKey("base_url")
        val API_KEY = stringPreferencesKey("api_key")
        val MODEL = stringPreferencesKey("model")
        val MONITOR_INTERVAL_MS = longPreferencesKey("monitor_interval_ms")
        val OVERLAY_ALPHA = floatPreferencesKey("overlay_alpha")
        val REPLY_TONE = stringPreferencesKey("reply_tone")
        val REGION_LEFT = floatPreferencesKey("region_left")
        val REGION_TOP = floatPreferencesKey("region_top")
        val REGION_RIGHT = floatPreferencesKey("region_right")
        val REGION_BOTTOM = floatPreferencesKey("region_bottom")
        val SHOW_SLANG_TIPS = booleanPreferencesKey("show_slang_tips")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val region = CaptureRegion(
            left = prefs[Keys.REGION_LEFT] ?: 0.03f,
            top = prefs[Keys.REGION_TOP] ?: 0.14f,
            right = prefs[Keys.REGION_RIGHT] ?: 0.97f,
            bottom = prefs[Keys.REGION_BOTTOM] ?: 0.76f
        )
        val savedKey = prefs[Keys.API_KEY] ?: ""
        val defaultMode = if (savedKey.isNotBlank()) {
            TranslationEngineMode.AI_ENHANCED
        } else {
            TranslationEngineMode.OFFLINE_FREE
        }
        val mode = prefs[Keys.ENGINE_MODE]?.let { TranslationEngineMode.fromKey(it) } ?: defaultMode

        val baseUrl = prefs[Keys.BASE_URL] ?: ProviderPreset.ZHIPU_FREE.baseUrl
        val savedModel = prefs[Keys.MODEL] ?: ProviderPreset.ZHIPU_FREE.defaultModel
        AppSettings(
            engineMode = mode,
            baseUrl = baseUrl,
            apiKey = savedKey,
            model = if (baseUrl.trimEnd('/') == ProviderPreset.ZHIPU_FREE.baseUrl && savedModel == "glm-4-flash") {
                ProviderPreset.ZHIPU_FREE.defaultModel
            } else savedModel,
            monitorIntervalMs = prefs[Keys.MONITOR_INTERVAL_MS] ?: 1800L,
            overlayAlpha = prefs[Keys.OVERLAY_ALPHA] ?: 0.92f,
            defaultReplyTone = ReplyTone.fromKey(prefs[Keys.REPLY_TONE]),
            captureRegion = if (region.isValid()) region else CaptureRegion(),
            showSlangTips = prefs[Keys.SHOW_SLANG_TIPS] ?: true
        )
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun saveEngineMode(mode: TranslationEngineMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ENGINE_MODE] = mode.key
        }
    }

    suspend fun saveApiConfig(baseUrl: String, apiKey: String, model: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BASE_URL] = baseUrl.trim()
            prefs[Keys.API_KEY] = apiKey.trim()
            prefs[Keys.MODEL] = model.trim()
        }
    }

    suspend fun savePreferences(
        monitorIntervalMs: Long,
        overlayAlpha: Float,
        defaultReplyTone: ReplyTone,
        showSlangTips: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MONITOR_INTERVAL_MS] = monitorIntervalMs.coerceIn(1000L, 6000L)
            prefs[Keys.OVERLAY_ALPHA] = overlayAlpha.coerceIn(0.45f, 1.0f)
            prefs[Keys.REPLY_TONE] = defaultReplyTone.key
            prefs[Keys.SHOW_SLANG_TIPS] = showSlangTips
        }
    }

    suspend fun saveCaptureRegion(region: CaptureRegion) {
        if (!region.isValid()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.REGION_LEFT] = region.left
            prefs[Keys.REGION_TOP] = region.top
            prefs[Keys.REGION_RIGHT] = region.right
            prefs[Keys.REGION_BOTTOM] = region.bottom
        }
    }
}
