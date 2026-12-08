package com.m7md.wallrotator.testing

import android.net.Uri
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.core.model.ImportResult
import com.m7md.wallrotator.core.model.RotationMode
import com.m7md.wallrotator.core.model.RotationSettings
import com.m7md.wallrotator.core.model.RotationTrigger
import com.m7md.wallrotator.core.model.WallpaperId
import com.m7md.wallrotator.core.model.WallpaperItem
import com.m7md.wallrotator.data.library.WallpaperLibrary
import com.m7md.wallrotator.data.settings.SettingsRepository
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSettingsRepository : SettingsRepository {
    val rotationState = MutableStateFlow(RotationSettings())
    val clockState = MutableStateFlow(ClockSettings())
    val nextState = MutableStateFlow(0L)
    var clockWrites = 0
        private set

    override val rotation: Flow<RotationSettings> = rotationState
    override val clock: Flow<ClockSettings> = clockState
    override val nextRotationAt: Flow<Long> = nextState

    override suspend fun setRotationEnabled(enabled: Boolean) {
        rotationState.value = rotationState.value.copy(enabled = enabled)
    }

    override suspend fun setRotationTrigger(trigger: RotationTrigger) {
        rotationState.value = rotationState.value.copy(trigger = trigger)
    }

    override suspend fun setRotationMode(mode: RotationMode) {
        rotationState.value = rotationState.value.copy(mode = mode)
    }

    override suspend fun setNextRotationAt(epochMillis: Long) {
        nextState.value = epochMillis
    }

    override suspend fun updateClock(transform: (ClockSettings) -> ClockSettings) {
        clockWrites++
        clockState.value = transform(clockState.value).normalized()
    }

    override suspend fun resetClock() {
        clockWrites++
        clockState.value = ClockSettings()
    }
}

class FakeWallpaperLibrary : WallpaperLibrary {
    val itemsState = MutableStateFlow<List<WallpaperItem>>(emptyList())
    val currentState = MutableStateFlow<WallpaperItem?>(null)

    override val items: Flow<List<WallpaperItem>> = itemsState
    override val current: Flow<WallpaperItem?> = currentState

    override fun fileOf(item: WallpaperItem): File = File("wallpapers", item.fileName)

    override suspend fun import(uris: List<Uri>): ImportResult =
        ImportResult(added = 0, skippedOverLimit = 0, unsupported = 0, tooLarge = 0, failed = 0)

    override suspend fun remove(id: WallpaperId) {
        itemsState.value = itemsState.value.filterNot { it.id == id }
    }

    override suspend fun reorder(ids: List<WallpaperId>) {
        val byId = itemsState.value.associateBy { it.id }
        itemsState.value = ids.mapNotNull { byId[it] }
    }

    override suspend fun setCurrent(id: WallpaperId) {
        currentState.value = itemsState.value.firstOrNull { it.id == id }
    }

    override suspend fun clear() {
        itemsState.value = emptyList()
        currentState.value = null
    }
}
