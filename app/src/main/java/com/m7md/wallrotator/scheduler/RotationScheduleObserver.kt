package com.m7md.wallrotator.scheduler

import android.util.Log
import com.m7md.wallrotator.core.di.ApplicationScope
import com.m7md.wallrotator.core.model.LibraryLimits
import com.m7md.wallrotator.core.model.RotationTrigger
import com.m7md.wallrotator.data.library.WallpaperLibrary
import com.m7md.wallrotator.data.settings.SettingsRepository
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The UI only writes DataStore; this re-schedules automatically when relevant settings change. */
@Singleton
class RotationScheduleObserver @Inject constructor(
    private val settings: SettingsRepository,
    private val library: WallpaperLibrary,
    private val scheduler: RotationScheduler,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val started = AtomicBoolean(false)

    private data class ScheduleKey(
        val enabled: Boolean,
        val trigger: RotationTrigger,
        val hasEnoughItems: Boolean,
    )

    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            var isFirst = true
            combine(
                settings.rotation,
                library.items.map { it.size >= LibraryLimits.MIN_ITEMS },
            ) { rotation, enough -> ScheduleKey(rotation.enabled, rotation.trigger, enough) }
                .distinctUntilChanged()
                .collect {
                    try {
                        scheduler.reschedule(resetTimer = !isFirst)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        Log.w(TAG, "Reschedule failed", error)
                    }
                    isFirst = false
                }
        }
    }

    private companion object {
        const val TAG = "ScheduleObserver"
    }
}
