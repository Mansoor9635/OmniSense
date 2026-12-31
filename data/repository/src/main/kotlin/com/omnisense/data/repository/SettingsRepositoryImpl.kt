package com.omnisense.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.omnisense.core.domain.AccentPreset
import com.omnisense.core.domain.RankingProfile
import com.omnisense.core.domain.ResultDensity
import com.omnisense.core.domain.SearchScope
import com.omnisense.core.domain.SettingsRepository
import com.omnisense.core.domain.ThemeMode
import com.omnisense.core.domain.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.omniPrefs: DataStore<Preferences> by preferencesDataStore(name = "omnisense_prefs")

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : SettingsRepository {

    override val preferences: Flow<UserPreferences> = context.omniPrefs.data.map { p ->
        UserPreferences(
            onboardingCompleted = p[KEY_ONBOARDING] ?: false,
            themeMode = p[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            accentPreset = p[KEY_ACCENT]?.let { runCatching { AccentPreset.valueOf(it) }.getOrNull() } ?: AccentPreset.OPTICAL_TEAL,
            customAccentArgb = p[KEY_CUSTOM_ACCENT],
            useDynamicColor = p[KEY_DYNAMIC] ?: false,
            density = p[KEY_DENSITY]?.let { runCatching { ResultDensity.valueOf(it) }.getOrNull() } ?: ResultDensity.COMFORTABLE,
            mediaGridMode = p[KEY_GRID] ?: false,
            reduceMotion = p[KEY_REDUCE_MOTION] ?: false,
            rankingProfile = p[KEY_RANKING]?.let { runCatching { RankingProfile.valueOf(it) }.getOrNull() } ?: RankingProfile.BALANCED,
            searchHistoryEnabled = p[KEY_HISTORY] ?: true,
            defaultScope = p[KEY_SCOPE]?.let { runCatching { SearchScope.valueOf(it) }.getOrNull() } ?: SearchScope.ALL,
            chargingOnlyDeepIndex = p[KEY_CHARGING_ONLY] ?: true,
            biometricLockAudit = p[KEY_BIOMETRIC_AUDIT] ?: false,
        )
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        context.omniPrefs.edit { it[KEY_ONBOARDING] = completed }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.omniPrefs.edit { it[KEY_THEME] = mode.name }
    }

    override suspend fun setAccentPreset(preset: AccentPreset) {
        context.omniPrefs.edit {
            it[KEY_ACCENT] = preset.name
            it.remove(KEY_CUSTOM_ACCENT)
        }
    }

    override suspend fun setCustomAccentArgb(argb: Long?) {
        context.omniPrefs.edit {
            if (argb == null) it.remove(KEY_CUSTOM_ACCENT) else it[KEY_CUSTOM_ACCENT] = argb
        }
    }

    override suspend fun setUseDynamicColor(enabled: Boolean) {
        context.omniPrefs.edit { it[KEY_DYNAMIC] = enabled }
    }

    override suspend fun setDensity(density: ResultDensity) {
        context.omniPrefs.edit { it[KEY_DENSITY] = density.name }
    }

    override suspend fun setMediaGridMode(enabled: Boolean) {
        context.omniPrefs.edit { it[KEY_GRID] = enabled }
    }

    override suspend fun setReduceMotion(enabled: Boolean) {
        context.omniPrefs.edit { it[KEY_REDUCE_MOTION] = enabled }
    }

    override suspend fun setRankingProfile(profile: RankingProfile) {
        context.omniPrefs.edit { it[KEY_RANKING] = profile.name }
    }

    override suspend fun setSearchHistoryEnabled(enabled: Boolean) {
        context.omniPrefs.edit { it[KEY_HISTORY] = enabled }
    }

    override suspend fun setDefaultScope(scope: SearchScope) {
        context.omniPrefs.edit { it[KEY_SCOPE] = scope.name }
    }

    override suspend fun setChargingOnlyDeepIndex(enabled: Boolean) {
        context.omniPrefs.edit { it[KEY_CHARGING_ONLY] = enabled }
    }

    override suspend fun setBiometricLockAudit(enabled: Boolean) {
        context.omniPrefs.edit { it[KEY_BIOMETRIC_AUDIT] = enabled }
    }

    override suspend fun resetPreferences() {
        context.omniPrefs.edit { prefs ->
            val onboarded = prefs[KEY_ONBOARDING] ?: false
            prefs.clear()
            prefs[KEY_ONBOARDING] = onboarded
        }
    }

    private companion object {
        val KEY_ONBOARDING = booleanPreferencesKey("onboarding_completed")
        val KEY_THEME = stringPreferencesKey("theme_mode")
        val KEY_ACCENT = stringPreferencesKey("accent_preset")
        val KEY_CUSTOM_ACCENT = longPreferencesKey("custom_accent_argb")
        val KEY_DYNAMIC = booleanPreferencesKey("dynamic_color")
        val KEY_DENSITY = stringPreferencesKey("density")
        val KEY_GRID = booleanPreferencesKey("media_grid")
        val KEY_REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val KEY_RANKING = stringPreferencesKey("ranking_profile")
        val KEY_HISTORY = booleanPreferencesKey("search_history")
        val KEY_SCOPE = stringPreferencesKey("default_scope")
        val KEY_CHARGING_ONLY = booleanPreferencesKey("charging_only_deep")
        val KEY_BIOMETRIC_AUDIT = booleanPreferencesKey("biometric_lock_audit")
    }
}
