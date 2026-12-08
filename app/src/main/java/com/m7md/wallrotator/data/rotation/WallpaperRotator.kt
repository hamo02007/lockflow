package com.m7md.wallrotator.data.rotation

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.m7md.wallrotator.core.model.RotationTrigger
import com.m7md.wallrotator.core.model.WallpaperId
import com.m7md.wallrotator.core.model.WallpaperItem
import com.m7md.wallrotator.core.time.TimeSource
import com.m7md.wallrotator.data.library.LibraryCodec
import com.m7md.wallrotator.data.library.WallpaperFiles
import com.m7md.wallrotator.data.settings.PreferenceKeys
import com.m7md.wallrotator.data.settings.PreferencesMapper
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Read-decide-write in ONE DataStore transaction → never advances twice from the same state. */
@Singleton
class WallpaperRotator @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val files: WallpaperFiles,
    private val time: TimeSource,
    private val random: Random,
) {
    private val mutex = Mutex()

    suspend fun advance(): WallpaperItem? = mutex.withLock {
        var chosen: WallpaperItem? = null
        dataStore.edit { prefs ->
            val items = LibraryCodec.decode(prefs[PreferenceKeys.LIBRARY_JSON])
            if (items.isNotEmpty()) {
                val rotation = PreferencesMapper.rotation(prefs)
                val currentName = prefs[PreferenceKeys.CURRENT_WALLPAPER_URI]?.let(WallpaperFiles::fileNameOf)
                val currentId = items.firstOrNull { it.fileName == currentName }?.id
                val bag = prefs[PreferenceKeys.SHUFFLE_BAG].orEmpty().map(::WallpaperId).toSet()

                val decision = RotationPolicy.next(
                    items = items.map { it.id },
                    current = currentId,
                    mode = rotation.mode,
                    shownInCycle = bag,
                    random = random,
                )
                val item = decision?.let { d -> items.firstOrNull { it.id == d.next } }
                if (decision != null && item != null) {
                    val now = time.nowMillis()
                    prefs[PreferenceKeys.CURRENT_WALLPAPER_URI] = files.uriStringOf(item)
                    prefs[PreferenceKeys.SHUFFLE_BAG] = decision.shownInCycle.mapTo(HashSet()) { it.raw }
                    prefs[PreferenceKeys.LAST_ROTATION_AT] = now
                    val trigger = rotation.trigger
                    if (rotation.enabled && trigger is RotationTrigger.Every) {
                        prefs[PreferenceKeys.NEXT_ROTATION_AT] = now + trigger.minutes * MILLIS_PER_MINUTE
                    } else {
                        prefs.remove(PreferenceKeys.NEXT_ROTATION_AT)
                    }
                    chosen = item
                }
            }
        }
        chosen
    }

    /** True when a timed rotation is overdue (engine catches up after Doze). */
    suspend fun isDue(): Boolean {
        val prefs = dataStore.data.first()
        val rotation = PreferencesMapper.rotation(prefs)
        val next = prefs[PreferenceKeys.NEXT_ROTATION_AT] ?: 0L
        return rotation.enabled &&
            rotation.trigger is RotationTrigger.Every &&
            next > 0L &&
            time.nowMillis() >= next - DUE_TOLERANCE_MS
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
        const val DUE_TOLERANCE_MS = 1_000L
    }
}
