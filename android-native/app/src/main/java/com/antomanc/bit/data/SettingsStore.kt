package com.antomanc.bit.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "bit_settings")

class SettingsStore(private val context: Context) {
    private val unitKey = stringPreferencesKey("unit")
    private val autoSaveKey = booleanPreferencesKey("auto_save")
    private val dynamicColorKey = booleanPreferencesKey("dynamic_color")
    private val keepScreenOnKey = booleanPreferencesKey("keep_screen_on")
    private val hapticsKey = booleanPreferencesKey("haptics")
    private val themeKey = stringPreferencesKey("theme")

    val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences ->
            AppSettings(
                unit = enumValue(preferences[unitKey], WeightUnit.Grams),
                autoSave = preferences[autoSaveKey] ?: true,
                dynamicColor = preferences[dynamicColorKey] ?: false,
                keepScreenOn = preferences[keepScreenOnKey] ?: true,
                haptics = preferences[hapticsKey] ?: true,
                theme = enumValue(preferences[themeKey], ThemeChoice.Sage),
            )
        }

    suspend fun setUnit(value: WeightUnit) = put { it[unitKey] = value.name }
    suspend fun setAutoSave(value: Boolean) = put { it[autoSaveKey] = value }
    suspend fun setDynamicColor(value: Boolean) = put { it[dynamicColorKey] = value }
    suspend fun setKeepScreenOn(value: Boolean) = put { it[keepScreenOnKey] = value }
    suspend fun setHaptics(value: Boolean) = put { it[hapticsKey] = value }
    suspend fun setTheme(value: ThemeChoice) = put { it[themeKey] = value.name }

    private suspend fun put(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsDataStore.edit { block(it) }
    }

    private inline fun <reified T : Enum<T>> enumValue(raw: String?, fallback: T): T =
        raw?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback
}
