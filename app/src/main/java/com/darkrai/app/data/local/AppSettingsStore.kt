package com.darkrai.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.darkraiDataStore by preferencesDataStore(name = "darkrai_settings")

data class AppSettings(
    val activeLogoPresetId: String = "",
    val defaultTargetHeight: Int = 1080,
    val autoApproveEnabled: Boolean = false,
    val autoApproveThreshold: Int = 88,
    val defaultScheduleHours: Int = 2,
    val creatorNiche: String = "AI Shorts & Tech Automation"
)

class AppSettingsStore(private val context: Context) {
    private val keyLogoId = stringPreferencesKey("active_logo_preset_id")
    private val keyTargetHeight = intPreferencesKey("default_target_height")
    private val keyAutoApprove = booleanPreferencesKey("auto_approve_enabled")
    private val keyAutoThreshold = intPreferencesKey("auto_approve_threshold")
    private val keyScheduleHours = intPreferencesKey("default_schedule_hours")
    private val keyNiche = stringPreferencesKey("creator_niche")

    val settingsFlow: Flow<AppSettings> = context.darkraiDataStore.data.map { prefs ->
        AppSettings(
            activeLogoPresetId = prefs[keyLogoId].orEmpty(),
            defaultTargetHeight = if ((prefs[keyTargetHeight] ?: 1080) <= 720) 720 else 1080,
            autoApproveEnabled = prefs[keyAutoApprove] ?: false,
            autoApproveThreshold = (prefs[keyAutoThreshold] ?: 88).coerceIn(50, 100),
            defaultScheduleHours = (prefs[keyScheduleHours] ?: 2).coerceIn(1, 24),
            creatorNiche = prefs[keyNiche]?.ifBlank { "AI Shorts & Tech Automation" }
                ?: "AI Shorts & Tech Automation"
        )
    }

    suspend fun setActiveLogoPresetId(id: String) {
        context.darkraiDataStore.edit { it[keyLogoId] = id }
    }

    suspend fun setDefaultTargetHeight(height: Int) {
        context.darkraiDataStore.edit { it[keyTargetHeight] = if (height <= 720) 720 else 1080 }
    }

    suspend fun setAutoApprove(enabled: Boolean, threshold: Int) {
        context.darkraiDataStore.edit {
            it[keyAutoApprove] = enabled
            it[keyAutoThreshold] = threshold.coerceIn(50, 100)
        }
    }

    suspend fun setDefaultScheduleHours(hours: Int) {
        context.darkraiDataStore.edit { it[keyScheduleHours] = hours.coerceIn(1, 24) }
    }

    suspend fun setCreatorNiche(niche: String) {
        context.darkraiDataStore.edit { it[keyNiche] = niche.trim().ifBlank { "AI Shorts & Tech Automation" } }
    }
}
