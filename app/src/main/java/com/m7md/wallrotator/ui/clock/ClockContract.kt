package com.m7md.wallrotator.ui.clock

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.m7md.wallrotator.core.model.ClockFontStyle
import com.m7md.wallrotator.core.model.ClockLayout
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.core.model.SecondHandMode
import java.io.File

@Immutable
data class ClockPreviewBackground(
    val file: File,
    val isVideo: Boolean,
)

sealed interface ClockUiState {
    data object Loading : ClockUiState

    @Immutable
    data class Ready(
        val settings: ClockSettings,
        val background: ClockPreviewBackground?,
        val previewNotifications: Boolean = false,
        /** True between a local edit and the moment DataStore confirms it. */
        val hasPendingWrite: Boolean = false,
    ) : ClockUiState
}

sealed interface ClockEvent {
    data class LayoutSelected(val layout: ClockLayout) : ClockEvent
    data class FontSelected(val font: ClockFontStyle) : ClockEvent
    data class WeightChanged(val weight: Int) : ClockEvent
    data class SizeChanged(val scale: Float) : ClockEvent
    data class StretchChanged(val stretch: Float) : ClockEvent
    data class AlphaChanged(val alpha: Float) : ClockEvent
    data class ColorSelected(val color: Int) : ClockEvent
    data class PositionXChanged(val x: Float) : ClockEvent
    data class PositionYChanged(val y: Float) : ClockEvent
    data class SecondHandSelected(val mode: SecondHandMode) : ClockEvent
    data class ShowSecondsChanged(val show: Boolean) : ClockEvent
    data class ShowDateChanged(val show: Boolean) : ClockEvent
    data class Use24HourChanged(val use24Hour: Boolean) : ClockEvent
    data class ReactToNotificationsChanged(val react: Boolean) : ClockEvent
    data class SecondaryZoneSelected(val zoneId: String) : ClockEvent
    data class PreviewNotificationsChanged(val show: Boolean) : ClockEvent
    data object ResetRequested : ClockEvent
}

sealed interface ClockEffect {
    data class Message(@StringRes val messageRes: Int) : ClockEffect
}
