package com.m7md.wallrotator.data.settings

import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.core.model.RotationMode
import com.m7md.wallrotator.core.model.RotationSettings
import com.m7md.wallrotator.core.model.RotationTrigger
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val rotation: Flow<RotationSettings>
    val clock: Flow<ClockSettings>

    /** Epoch millis of the next scheduled rotation, 0 when nothing is scheduled. */
    val nextRotationAt: Flow<Long>

    suspend fun setRotationEnabled(enabled: Boolean)
    suspend fun setRotationTrigger(trigger: RotationTrigger)
    suspend fun setRotationMode(mode: RotationMode)
    suspend fun setNextRotationAt(epochMillis: Long)

    suspend fun updateClock(transform: (ClockSettings) -> ClockSettings)
    suspend fun resetClock()
}
