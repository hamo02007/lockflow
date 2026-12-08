package com.m7md.wallrotator.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.core.model.RotationMode
import com.m7md.wallrotator.core.model.RotationSettings
import com.m7md.wallrotator.core.model.RotationTrigger
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    override val rotation: Flow<RotationSettings> =
        safeData.map(PreferencesMapper::rotation).distinctUntilChanged()

    override val clock: Flow<ClockSettings> =
        safeData.map(PreferencesMapper::clock).distinctUntilChanged()

    override val nextRotationAt: Flow<Long> =
        safeData.map { it[PreferenceKeys.NEXT_ROTATION_AT] ?: 0L }.distinctUntilChanged()

    override suspend fun setRotationEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferenceKeys.ROTATION_ENABLED] = enabled }
    }

    override suspend fun setRotationTrigger(trigger: RotationTrigger) {
        dataStore.edit { PreferencesMapper.writeTrigger(it, trigger) }
    }

    override suspend fun setRotationMode(mode: RotationMode) {
        dataStore.edit {
            it[PreferenceKeys.ROTATION_MODE] = mode.name
            it.remove(PreferenceKeys.SHUFFLE_BAG)
        }
    }

    override suspend fun setNextRotationAt(epochMillis: Long) {
        dataStore.edit {
            if (epochMillis > 0L) it[PreferenceKeys.NEXT_ROTATION_AT] = epochMillis
            else it.remove(PreferenceKeys.NEXT_ROTATION_AT)
        }
    }

    override suspend fun updateClock(transform: (ClockSettings) -> ClockSettings) {
        dataStore.edit { prefs ->
            PreferencesMapper.writeClock(prefs, transform(PreferencesMapper.clock(prefs)))
        }
    }

    override suspend fun resetClock() {
        dataStore.edit { prefs -> PreferenceKeys.clearClock(prefs) }
    }
}
