package com.m7md.wallrotator.ui.setup

import androidx.compose.runtime.Immutable
import com.m7md.wallrotator.data.system.SystemStatus

/** System screens the user can be sent to with one tap. */
enum class SystemScreen {
    LIVE_WALLPAPER,
    NOTIFICATION_ACCESS,
    APP_DETAILS,
    EXACT_ALARMS,
    BATTERY,
}

sealed interface SetupUiState {
    data object Loading : SetupUiState

    @Immutable
    data class Ready(
        val status: SystemStatus,
        val listenerConnected: Boolean,
    ) : SetupUiState
}

sealed interface SetupEvent {
    data object Refresh : SetupEvent
    data class Open(val screen: SystemScreen) : SetupEvent
}

sealed interface SetupEffect {
    data class Launch(val screen: SystemScreen) : SetupEffect
}
