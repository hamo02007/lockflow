package com.m7md.wallrotator.data.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey

/** Every key of the single app DataStore. Library + rotation state live together so edits are atomic. */
internal object PreferenceKeys {
    val LIBRARY_JSON: Preferences.Key<String> = stringPreferencesKey("library_json")
    val CURRENT_WALLPAPER_URI: Preferences.Key<String> = stringPreferencesKey("current_wallpaper_uri")
    val SHUFFLE_BAG: Preferences.Key<Set<String>> = stringSetPreferencesKey("shuffle_bag")
    val LAST_ROTATION_AT: Preferences.Key<Long> = longPreferencesKey("last_rotation_at")
    val NEXT_ROTATION_AT: Preferences.Key<Long> = longPreferencesKey("next_rotation_at")

    val ROTATION_ENABLED: Preferences.Key<Boolean> = booleanPreferencesKey("rotation_enabled")
    val ROTATION_TRIGGER: Preferences.Key<String> = stringPreferencesKey("rotation_trigger")
    val ROTATION_INTERVAL_MINUTES: Preferences.Key<Int> = intPreferencesKey("rotation_interval_minutes")
    val ROTATION_MODE: Preferences.Key<String> = stringPreferencesKey("rotation_mode")

    val CLOCK_LAYOUT: Preferences.Key<String> = stringPreferencesKey("clock_layout")
    val CLOCK_FONT: Preferences.Key<String> = stringPreferencesKey("clock_font")
    val CLOCK_WEIGHT: Preferences.Key<Int> = intPreferencesKey("clock_weight")
    val CLOCK_SIZE: Preferences.Key<Float> = floatPreferencesKey("clock_size")
    val CLOCK_STRETCH: Preferences.Key<Float> = floatPreferencesKey("clock_stretch")
    val CLOCK_COLOR: Preferences.Key<Int> = intPreferencesKey("clock_color")
    val CLOCK_ALPHA: Preferences.Key<Float> = floatPreferencesKey("clock_alpha")
    val CLOCK_POS_X: Preferences.Key<Float> = floatPreferencesKey("clock_pos_x")
    val CLOCK_POS_Y: Preferences.Key<Float> = floatPreferencesKey("clock_pos_y")
    val CLOCK_SECOND_HAND: Preferences.Key<String> = stringPreferencesKey("clock_second_hand")
    val CLOCK_SHOW_SECONDS: Preferences.Key<Boolean> = booleanPreferencesKey("clock_show_seconds")
    val CLOCK_SHOW_DATE: Preferences.Key<Boolean> = booleanPreferencesKey("clock_show_date")
    val CLOCK_24H: Preferences.Key<Boolean> = booleanPreferencesKey("clock_24h")
    val CLOCK_SECONDARY_ZONE: Preferences.Key<String> = stringPreferencesKey("clock_secondary_zone")
    val CLOCK_REACT_NOTIFICATIONS: Preferences.Key<Boolean> = booleanPreferencesKey("clock_react_notifications")

    fun clearClock(prefs: MutablePreferences) {
        prefs.remove(CLOCK_LAYOUT)
        prefs.remove(CLOCK_FONT)
        prefs.remove(CLOCK_WEIGHT)
        prefs.remove(CLOCK_SIZE)
        prefs.remove(CLOCK_STRETCH)
        prefs.remove(CLOCK_COLOR)
        prefs.remove(CLOCK_ALPHA)
        prefs.remove(CLOCK_POS_X)
        prefs.remove(CLOCK_POS_Y)
        prefs.remove(CLOCK_SECOND_HAND)
        prefs.remove(CLOCK_SHOW_SECONDS)
        prefs.remove(CLOCK_SHOW_DATE)
        prefs.remove(CLOCK_24H)
        prefs.remove(CLOCK_SECONDARY_ZONE)
        prefs.remove(CLOCK_REACT_NOTIFICATIONS)
    }

    const val TRIGGER_EVERY: String = "every"
    const val TRIGGER_SCREEN_ON: String = "screen_on"
}
