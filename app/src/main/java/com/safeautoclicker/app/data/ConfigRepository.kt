package com.safeautoclicker.app.data

import android.content.Context
import android.content.SharedPreferences
import com.safeautoclicker.app.model.AppSettings
import com.safeautoclicker.app.model.ClickMode
import com.safeautoclicker.app.model.ClickProfile
import com.safeautoclicker.app.model.MAX_DURATION_MS
import com.safeautoclicker.app.model.MIN_HOLD_MS
import com.safeautoclicker.app.model.MIN_INTERVAL_MS
import com.safeautoclicker.app.model.MIN_SWIPE_MS
import org.json.JSONArray
import org.json.JSONObject

class ConfigRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings = AppSettings(
        defaultIntervalMs = prefs.getLong(KEY_DEFAULT_INTERVAL, 300L)
            .coerceAtLeast(MIN_INTERVAL_MS),
        defaultHoldMs = prefs.getLong(KEY_DEFAULT_HOLD, 50L)
            .coerceIn(MIN_HOLD_MS, MAX_DURATION_MS),
        defaultSwipeMs = prefs.getLong(KEY_DEFAULT_SWIPE, 350L)
            .coerceIn(MIN_SWIPE_MS, MAX_DURATION_MS),
        targetSizeDp = prefs.getInt(KEY_TARGET_SIZE_DP, 52).coerceIn(40, 72),
        targetOpacity = prefs.getFloat(KEY_TARGET_OPACITY, 0.85f).coerceIn(0.4f, 1.0f),
        volumeDownStop = prefs.getBoolean(KEY_VOLUME_STOP, true)
    )

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putLong(KEY_DEFAULT_INTERVAL, settings.defaultIntervalMs.coerceAtLeast(MIN_INTERVAL_MS))
            .putLong(KEY_DEFAULT_HOLD, settings.defaultHoldMs.coerceIn(MIN_HOLD_MS, MAX_DURATION_MS))
            .putLong(KEY_DEFAULT_SWIPE, settings.defaultSwipeMs.coerceIn(MIN_SWIPE_MS, MAX_DURATION_MS))
            .putInt(KEY_TARGET_SIZE_DP, settings.targetSizeDp.coerceIn(40, 72))
            .putFloat(KEY_TARGET_OPACITY, settings.targetOpacity.coerceIn(0.4f, 1.0f))
            .putBoolean(KEY_VOLUME_STOP, settings.volumeDownStop)
            .apply()
    }

    fun loadProfiles(): MutableList<ClickProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return mutableListOf()
        return try {
            val array = JSONArray(raw)
            val list = mutableListOf<ClickProfile>()
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.let { list.add(ClickProfile.fromJson(it)) }
            }
            list
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveProfile(profile: ClickProfile) {
        val list = loadProfiles()
        val index = list.indexOfFirst { it.id == profile.id }
        if (index >= 0) {
            list[index] = profile
        } else {
            list.add(0, profile)
        }
        persistProfiles(list)
    }

    fun deleteProfile(profileId: String) {
        val list = loadProfiles().filterNot { it.id == profileId }
        persistProfiles(list)
    }

    fun importProfileFromJson(jsonText: String): ClickProfile? = try {
        val obj = JSONObject(jsonText.trim())
        val parsed = ClickProfile.fromJson(obj).deepCopy(newId = java.util.UUID.randomUUID().toString())
        if (parsed.steps.isEmpty()) {
            null
        } else {
            saveProfile(parsed)
            parsed
        }
    } catch (_: Exception) {
        null
    }

    fun exportProfileToJson(profile: ClickProfile): String = profile.toJson().toString(2)

    fun saveLastMode(mode: ClickMode) {
        prefs.edit().putString(KEY_LAST_MODE, mode.name).apply()
    }

    private fun persistProfiles(list: List<ClickProfile>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_PROFILES, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "safe_auto_clicker_prefs"
        private const val KEY_DEFAULT_INTERVAL = "default_interval_ms"
        private const val KEY_DEFAULT_HOLD = "default_hold_ms"
        private const val KEY_DEFAULT_SWIPE = "default_swipe_ms"
        private const val KEY_TARGET_SIZE_DP = "target_size_dp"
        private const val KEY_TARGET_OPACITY = "target_opacity"
        private const val KEY_VOLUME_STOP = "volume_down_stop"
        private const val KEY_PROFILES = "saved_profiles_json"
        private const val KEY_LAST_MODE = "last_mode"
    }
}
