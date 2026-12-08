package com.m7md.wallrotator.data.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.core.model.RotationSettings
import com.m7md.wallrotator.core.model.RotationTrigger

/** Pure Preferences <-> model conversion. Unknown / corrupt values fall back to defaults. */
internal object PreferencesMapper {

    private const val DEFAULT_INTERVAL_MINUTES = 15

    fun rotation(prefs: Preferences): RotationSettings {
        val defaults = RotationSettings()
        val trigger = when (prefs[PreferenceKeys.ROTATION_TRIGGER]) {
            PreferenceKeys.TRIGGER_SCREEN_ON -> RotationTrigger.OnScreenOn
            else -> RotationTrigger.Every.of(
                prefs[PreferenceKeys.ROTATION_INTERVAL_MINUTES] ?: DEFAULT_INTERVAL_MINUTES,
            )
        }
        return RotationSettings(
            enabled = prefs[PreferenceKeys.ROTATION_ENABLED] ?: defaults.enabled,
            trigger = trigger,
            mode = enumOrDefault(prefs[PreferenceKeys.ROTATION_MODE], defaults.mode),
        )
    }

    fun writeTrigger(prefs: MutablePreferences, trigger: RotationTrigger) {
        when (trigger) {
            is RotationTrigger.Every -> {
                prefs[PreferenceKeys.ROTATION_TRIGGER] = PreferenceKeys.TRIGGER_EVERY
                prefs[PreferenceKeys.ROTATION_INTERVAL_MINUTES] = RotationTrigger.Every.of(trigger.minutes).minutes
            }
            RotationTrigger.OnScreenOn -> {
                prefs[PreferenceKeys.ROTATION_TRIGGER] = PreferenceKeys.TRIGGER_SCREEN_ON
            }
        }
    }

    fun clock(prefs: Preferences): ClockSettings {
        val d = ClockSettings()
        val font = enumOrDefault(prefs[PreferenceKeys.CLOCK_FONT], d.font)
        return ClockSettings(
            layout = enumOrDefault(prefs[PreferenceKeys.CLOCK_LAYOUT], d.layout),
            font = font,
            weight = prefs[PreferenceKeys.CLOCK_WEIGHT] ?: font.defaultWeight,
            sizeScale = prefs[PreferenceKeys.CLOCK_SIZE] ?: d.sizeScale,
            stretch = prefs[PreferenceKeys.CLOCK_STRETCH] ?: d.stretch,
            color = prefs[PreferenceKeys.CLOCK_COLOR] ?: d.color,
            alpha = prefs[PreferenceKeys.CLOCK_ALPHA] ?: d.alpha,
            positionX = prefs[PreferenceKeys.CLOCK_POS_X] ?: d.positionX,
            positionY = prefs[PreferenceKeys.CLOCK_POS_Y] ?: d.positionY,
            secondHand = enumOrDefault(prefs[PreferenceKeys.CLOCK_SECOND_HAND], d.secondHand),
            showSeconds = prefs[PreferenceKeys.CLOCK_SHOW_SECONDS] ?: d.showSeconds,
            showDate = prefs[PreferenceKeys.CLOCK_SHOW_DATE] ?: d.showDate,
            use24Hour = prefs[PreferenceKeys.CLOCK_24H] ?: d.use24Hour,
            secondaryZoneId = prefs[PreferenceKeys.CLOCK_SECONDARY_ZONE] ?: d.secondaryZoneId,
            reactToNotifications = prefs[PreferenceKeys.CLOCK_REACT_NOTIFICATIONS] ?: d.reactToNotifications,
        ).normalized()
    }

    fun writeClock(prefs: MutablePreferences, settings: ClockSettings) {
        val s = settings.normalized()
        prefs[PreferenceKeys.CLOCK_LAYOUT] = s.layout.name
        prefs[PreferenceKeys.CLOCK_FONT] = s.font.name
        prefs[PreferenceKeys.CLOCK_WEIGHT] = s.weight
        prefs[PreferenceKeys.CLOCK_SIZE] = s.sizeScale
        prefs[PreferenceKeys.CLOCK_STRETCH] = s.stretch
        prefs[PreferenceKeys.CLOCK_COLOR] = s.color
        prefs[PreferenceKeys.CLOCK_ALPHA] = s.alpha
        prefs[PreferenceKeys.CLOCK_POS_X] = s.positionX
        prefs[PreferenceKeys.CLOCK_POS_Y] = s.positionY
        prefs[PreferenceKeys.CLOCK_SECOND_HAND] = s.secondHand.name
        prefs[PreferenceKeys.CLOCK_SHOW_SECONDS] = s.showSeconds
        prefs[PreferenceKeys.CLOCK_SHOW_DATE] = s.showDate
        prefs[PreferenceKeys.CLOCK_24H] = s.use24Hour
        prefs[PreferenceKeys.CLOCK_SECONDARY_ZONE] = s.secondaryZoneId
        prefs[PreferenceKeys.CLOCK_REACT_NOTIFICATIONS] = s.reactToNotifications
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        name?.let { value -> enumValues<T>().firstOrNull { it.name == value } } ?: default
}
