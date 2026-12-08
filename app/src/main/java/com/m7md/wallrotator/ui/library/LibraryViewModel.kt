package com.m7md.wallrotator.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.m7md.wallrotator.R
import com.m7md.wallrotator.core.model.LibraryLimits
import com.m7md.wallrotator.core.model.MediaType
import com.m7md.wallrotator.core.model.RotationSettings
import com.m7md.wallrotator.core.model.RotationTrigger
import com.m7md.wallrotator.core.model.WallpaperId
import com.m7md.wallrotator.core.model.WallpaperItem
import com.m7md.wallrotator.data.library.WallpaperLibrary
import com.m7md.wallrotator.data.rotation.WallpaperRotator
import com.m7md.wallrotator.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val library: WallpaperLibrary,
    private val settings: SettingsRepository,
    private val rotator: WallpaperRotator,
) : ViewModel() {

    private val _state = MutableStateFlow<LibraryUiState>(LibraryUiState.Loading)
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    private val _effects = Channel<LibraryEffect>(Channel.BUFFERED)
    val effects: Flow<LibraryEffect> = _effects.receiveAsFlow()

    private data class Snapshot(
        val items: List<WallpaperItem>,
        val current: WallpaperItem?,
        val rotation: RotationSettings,
        val nextRotationAt: Long,
    )

    init {
        viewModelScope.launch {
            combine(
                library.items,
                library.current,
                settings.rotation,
                settings.nextRotationAt,
            ) { items, current, rotation, next -> Snapshot(items, current, rotation, next) }
                .collect { snapshot ->
                    val tiles = snapshot.items.mapIndexed { index, item ->
                        WallpaperTileUi(
                            id = item.id,
                            file = library.fileOf(item),
                            isVideo = item.type == MediaType.VIDEO,
                            position = index + 1,
                        )
                    }
                    _state.update { previous ->
                        when (previous) {
                            LibraryUiState.Loading -> LibraryUiState.Ready(
                                tiles = tiles,
                                currentId = snapshot.current?.id,
                                rotation = snapshot.rotation,
                                nextRotationAt = snapshot.nextRotationAt,
                            )
                            is LibraryUiState.Ready -> previous.copy(
                                tiles = tiles,
                                currentId = snapshot.current?.id,
                                rotation = snapshot.rotation,
                                nextRotationAt = snapshot.nextRotationAt,
                                selectedId = previous.selectedId?.takeIf { id -> tiles.any { it.id == id } },
                            )
                        }
                    }
                }
        }
    }

    fun onEvent(event: LibraryEvent) {
        when (event) {
            is LibraryEvent.MediaPicked -> importMedia(event)
            is LibraryEvent.TileClicked -> updateReady { it.copy(selectedId = event.id) }
            LibraryEvent.SheetDismissed -> updateReady { it.copy(selectedId = null) }
            is LibraryEvent.ShowNow -> {
                updateReady { it.copy(selectedId = null) }
                viewModelScope.launch { library.setCurrent(event.id) }
            }
            is LibraryEvent.MoveEarlier -> move(event.id, delta = -1)
            is LibraryEvent.MoveLater -> move(event.id, delta = 1)
            is LibraryEvent.Remove -> remove(event.id)
            LibraryEvent.ClearRequested -> updateReady { it.copy(showClearDialog = true) }
            LibraryEvent.ClearDismissed -> updateReady { it.copy(showClearDialog = false) }
            LibraryEvent.ClearConfirmed -> clearAll()
            is LibraryEvent.RotationToggled -> toggleRotation(event.enabled)
            is LibraryEvent.IntervalSelected -> viewModelScope.launch {
                settings.setRotationTrigger(RotationTrigger.Every.of(event.minutes))
            }
            LibraryEvent.ScreenOnSelected -> viewModelScope.launch {
                settings.setRotationTrigger(RotationTrigger.OnScreenOn)
            }
            is LibraryEvent.ModeSelected -> viewModelScope.launch { settings.setRotationMode(event.mode) }
            is LibraryEvent.CustomIntervalChanged -> updateReady {
                it.copy(customIntervalText = event.text.filter(Char::isDigit).take(MAX_INTERVAL_DIGITS))
            }
            LibraryEvent.CustomIntervalSubmitted -> submitCustomInterval()
            LibraryEvent.RotateNow -> rotateNow()
        }
    }

    private fun importMedia(event: LibraryEvent.MediaPicked) {
        if (event.uris.isEmpty()) return
        updateReady { it.copy(isImporting = true) }
        viewModelScope.launch {
            val result = library.import(event.uris)
            updateReady { it.copy(isImporting = false) }
            _effects.send(LibraryEffect.ImportFinished(result))
        }
    }

    private fun move(id: WallpaperId, delta: Int) {
        val ready = _state.value as? LibraryUiState.Ready ?: return
        val ids = ready.tiles.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return
        ids.removeAt(from)
        ids.add(to, id)
        viewModelScope.launch { library.reorder(ids) }
    }

    private fun remove(id: WallpaperId) {
        val ready = _state.value as? LibraryUiState.Ready ?: return
        updateReady { it.copy(selectedId = null) }
        viewModelScope.launch {
            library.remove(id)
            if (ready.rotation.enabled && ready.count - 1 < LibraryLimits.MIN_ITEMS) {
                settings.setRotationEnabled(false)
                _effects.send(LibraryEffect.Message(R.string.rotation_stopped_below_minimum))
            }
        }
    }

    private fun clearAll() {
        updateReady { it.copy(showClearDialog = false, selectedId = null) }
        viewModelScope.launch {
            library.clear()
            settings.setRotationEnabled(false)
            _effects.send(LibraryEffect.Message(R.string.library_cleared))
        }
    }

    private fun toggleRotation(enabled: Boolean) {
        val ready = _state.value as? LibraryUiState.Ready ?: return
        viewModelScope.launch {
            if (enabled && !ready.hasMinimum) {
                _effects.send(LibraryEffect.Message(R.string.rotation_needs_minimum))
            } else {
                settings.setRotationEnabled(enabled)
            }
        }
    }

    private fun submitCustomInterval() {
        val ready = _state.value as? LibraryUiState.Ready ?: return
        val minutes = ready.customIntervalText.toIntOrNull()
        viewModelScope.launch {
            if (minutes == null || minutes !in RotationTrigger.Every.MIN_MINUTES..RotationTrigger.Every.MAX_MINUTES) {
                _effects.send(LibraryEffect.Message(R.string.interval_invalid))
            } else {
                settings.setRotationTrigger(RotationTrigger.Every.of(minutes))
                updateReady { it.copy(customIntervalText = "") }
            }
        }
    }

    private fun rotateNow() {
        val ready = _state.value as? LibraryUiState.Ready ?: return
        viewModelScope.launch {
            if (ready.count == 0) {
                _effects.send(LibraryEffect.Message(R.string.library_empty_title))
            } else {
                rotator.advance()
            }
        }
    }

    private inline fun updateReady(crossinline transform: (LibraryUiState.Ready) -> LibraryUiState.Ready) {
        _state.update { current ->
            if (current is LibraryUiState.Ready) transform(current) else current
        }
    }

    private companion object {
        const val MAX_INTERVAL_DIGITS = 4
    }
}
