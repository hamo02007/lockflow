package com.m7md.wallrotator.ui.library

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.m7md.wallrotator.core.model.ImportResult
import com.m7md.wallrotator.core.model.LibraryLimits
import com.m7md.wallrotator.core.model.RotationMode
import com.m7md.wallrotator.core.model.RotationSettings
import com.m7md.wallrotator.core.model.WallpaperId
import java.io.File

@Immutable
data class WallpaperTileUi(
    val id: WallpaperId,
    val file: File,
    val isVideo: Boolean,
    val position: Int,
)

sealed interface LibraryUiState {
    data object Loading : LibraryUiState

    @Immutable
    data class Ready(
        val tiles: List<WallpaperTileUi>,
        val currentId: WallpaperId?,
        val rotation: RotationSettings,
        val nextRotationAt: Long,
        val isImporting: Boolean = false,
        val selectedId: WallpaperId? = null,
        val showClearDialog: Boolean = false,
        val customIntervalText: String = "",
    ) : LibraryUiState {
        val count: Int get() = tiles.size
        val remaining: Int get() = (LibraryLimits.MAX_ITEMS - tiles.size).coerceAtLeast(0)
        val hasMinimum: Boolean get() = tiles.size >= LibraryLimits.MIN_ITEMS
        val selectedTile: WallpaperTileUi? get() = tiles.firstOrNull { it.id == selectedId }
    }
}

sealed interface LibraryEvent {
    data class MediaPicked(val uris: List<Uri>) : LibraryEvent
    data class TileClicked(val id: WallpaperId) : LibraryEvent
    data object SheetDismissed : LibraryEvent
    data class ShowNow(val id: WallpaperId) : LibraryEvent
    data class MoveEarlier(val id: WallpaperId) : LibraryEvent
    data class MoveLater(val id: WallpaperId) : LibraryEvent
    data class Remove(val id: WallpaperId) : LibraryEvent
    data object ClearRequested : LibraryEvent
    data object ClearConfirmed : LibraryEvent
    data object ClearDismissed : LibraryEvent
    data class RotationToggled(val enabled: Boolean) : LibraryEvent
    data class IntervalSelected(val minutes: Int) : LibraryEvent
    data object ScreenOnSelected : LibraryEvent
    data class ModeSelected(val mode: RotationMode) : LibraryEvent
    data class CustomIntervalChanged(val text: String) : LibraryEvent
    data object CustomIntervalSubmitted : LibraryEvent
    data object RotateNow : LibraryEvent
}

sealed interface LibraryEffect {
    data class ImportFinished(val result: ImportResult) : LibraryEffect
    data class Message(@StringRes val messageRes: Int) : LibraryEffect
}
