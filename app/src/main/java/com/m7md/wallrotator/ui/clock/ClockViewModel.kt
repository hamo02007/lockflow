package com.m7md.wallrotator.ui.clock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.m7md.wallrotator.R
import com.m7md.wallrotator.core.di.ApplicationScope
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.core.model.MediaType
import com.m7md.wallrotator.data.library.WallpaperLibrary
import com.m7md.wallrotator.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Sliders update the preview instantly from local state; DataStore (and therefore the real
 * lock screen) is written after a short debounce so dragging does not hammer the disk.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class ClockViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    library: WallpaperLibrary,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

    private val _state = MutableStateFlow<ClockUiState>(ClockUiState.Loading)
    val state: StateFlow<ClockUiState> = _state.asStateFlow()

    private val _effects = Channel<ClockEffect>(Channel.BUFFERED)
    val effects: Flow<ClockEffect> = _effects.receiveAsFlow()

    private val pendingWrites = MutableSharedFlow<ClockSettings>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.clock,
                library.current.map { item ->
                    item?.let { ClockPreviewBackground(library.fileOf(it), it.type == MediaType.VIDEO) }
                },
            ) { persisted, background -> persisted to background }
                .collect { (persisted, background) ->
                    _state.update { current ->
                        when (current) {
                            ClockUiState.Loading -> ClockUiState.Ready(settings = persisted, background = background)
                            is ClockUiState.Ready -> current.copy(
                                // Never overwrite a newer local edit with an older persisted value.
                                settings = if (current.hasPendingWrite) current.settings else persisted,
                                background = background,
                            )
                        }
                    }
                }
        }
        viewModelScope.launch {
            pendingWrites
                .debounce(PERSIST_DEBOUNCE_MS)
                .collectLatest { edited ->
                    settingsRepository.updateClock { edited }
                    _state.update { current ->
                        if (current is ClockUiState.Ready && current.settings == edited) {
                            current.copy(hasPendingWrite = false)
                        } else {
                            current
                        }
                    }
                }
        }
    }

    fun onEvent(event: ClockEvent) {
        when (event) {
            is ClockEvent.LayoutSelected -> edit { it.copy(layout = event.layout) }
            is ClockEvent.FontSelected -> edit { it.withFont(event.font) }
            is ClockEvent.WeightChanged -> edit { it.copy(weight = event.weight) }
            is ClockEvent.SizeChanged -> edit { it.copy(sizeScale = event.scale) }
            is ClockEvent.StretchChanged -> edit { it.copy(stretch = event.stretch) }
            is ClockEvent.AlphaChanged -> edit { it.copy(alpha = event.alpha) }
            is ClockEvent.ColorSelected -> edit { it.copy(color = event.color) }
            is ClockEvent.PositionXChanged -> edit { it.copy(positionX = event.x) }
            is ClockEvent.PositionYChanged -> edit { it.copy(positionY = event.y) }
            is ClockEvent.SecondHandSelected -> edit { it.copy(secondHand = event.mode) }
            is ClockEvent.ShowSecondsChanged -> edit { it.copy(showSeconds = event.show) }
            is ClockEvent.ShowDateChanged -> edit { it.copy(showDate = event.show) }
            is ClockEvent.Use24HourChanged -> edit { it.copy(use24Hour = event.use24Hour) }
            is ClockEvent.ReactToNotificationsChanged -> edit { it.copy(reactToNotifications = event.react) }
            is ClockEvent.SecondaryZoneSelected -> edit { it.copy(secondaryZoneId = event.zoneId) }
            is ClockEvent.PreviewNotificationsChanged -> _state.update { current ->
                if (current is ClockUiState.Ready) current.copy(previewNotifications = event.show) else current
            }
            ClockEvent.ResetRequested -> {
                edit { ClockSettings() }
                viewModelScope.launch { _effects.send(ClockEffect.Message(R.string.clock_reset_done)) }
            }
        }
    }

    private fun edit(transform: (ClockSettings) -> ClockSettings) {
        var edited: ClockSettings? = null
        _state.update { current ->
            if (current is ClockUiState.Ready) {
                val next = transform(current.settings).normalized()
                edited = next
                current.copy(settings = next, hasPendingWrite = true)
            } else {
                current
            }
        }
        edited?.let { pendingWrites.tryEmit(it) }
    }

    /** Leaving the screen mid-debounce must not lose the last change. */
    override fun onCleared() {
        val unsaved = (_state.value as? ClockUiState.Ready)?.takeIf { it.hasPendingWrite }?.settings
        if (unsaved != null) {
            applicationScope.launch { settingsRepository.updateClock { unsaved } }
        }
        super.onCleared()
    }

    companion object {
        const val PERSIST_DEBOUNCE_MS: Long = 150L
    }
}
