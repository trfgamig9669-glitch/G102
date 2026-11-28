package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.RgbEffectMode
import com.example.model.SavedProfilePreset
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.g102DataStore: DataStore<Preferences> by preferencesDataStore(name = "g102_control_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val READ_ONLY_MODE = booleanPreferencesKey("read_only_mode")
        val CONFIRM_DISRUPTIVE = booleanPreferencesKey("confirm_disruptive_writes")
        val SAVED_PRESETS_JSON = stringPreferencesKey("saved_presets_json")
    }

    val themeMode: Flow<AppThemeMode> = context.g102DataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE]
        AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.CYBER_NAVY
    }

    val readOnlyMode: Flow<Boolean> = context.g102DataStore.data.map { prefs ->
        prefs[Keys.READ_ONLY_MODE] ?: false
    }

    val confirmDisruptiveWrites: Flow<Boolean> = context.g102DataStore.data.map { prefs ->
        prefs[Keys.CONFIRM_DISRUPTIVE] ?: true
    }

    val savedPresets: Flow<List<SavedProfilePreset>> = context.g102DataStore.data.map { prefs ->
        parsePresets(prefs[Keys.SAVED_PRESETS_JSON])
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.g102DataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReadOnlyMode(enabled: Boolean) {
        context.g102DataStore.edit { it[Keys.READ_ONLY_MODE] = enabled }
    }

    suspend fun setConfirmDisruptiveWrites(enabled: Boolean) {
        context.g102DataStore.edit { it[Keys.CONFIRM_DISRUPTIVE] = enabled }
    }

    suspend fun savePreset(preset: SavedProfilePreset) {
        context.g102DataStore.edit { prefs ->
            val current = parsePresets(prefs[Keys.SAVED_PRESETS_JSON]).toMutableList()
            current.removeAll { it.id == preset.id }
            current.add(0, preset)
            prefs[Keys.SAVED_PRESETS_JSON] = encodePresets(current)
        }
    }

    suspend fun deletePreset(id: String) {
        context.g102DataStore.edit { prefs ->
            val current = parsePresets(prefs[Keys.SAVED_PRESETS_JSON]).filterNot { it.id == id }
            prefs[Keys.SAVED_PRESETS_JSON] = encodePresets(current)
        }
    }

    suspend fun clearAllPreferences() {
        context.g102DataStore.edit { it.clear() }
    }

    private fun parsePresets(json: String?): List<SavedProfilePreset> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val modeName = obj.optString("rgbMode", RgbEffectMode.STATIC.name)
                    add(
                        SavedProfilePreset(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            dpi = obj.getInt("dpi"),
                            pollingRateHz = obj.getInt("pollingRateHz"),
                            rgbMode = RgbEffectMode.entries.firstOrNull { it.name == modeName }
                                ?: RgbEffectMode.STATIC,
                            red = obj.getInt("red"),
                            green = obj.getInt("green"),
                            blue = obj.getInt("blue"),
                            speedMs = obj.getInt("speedMs"),
                            brightnessPercent = obj.getInt("brightnessPercent")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodePresets(list: List<SavedProfilePreset>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("dpi", item.dpi)
                    put("pollingRateHz", item.pollingRateHz)
                    put("rgbMode", item.rgbMode.name)
                    put("red", item.red)
                    put("green", item.green)
                    put("blue", item.blue)
                    put("speedMs", item.speedMs)
                    put("brightnessPercent", item.brightnessPercent)
                }
            )
        }
        return arr.toString()
    }
}
