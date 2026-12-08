package com.m7md.wallrotator.scheduler

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.m7md.wallrotator.core.model.RotationTrigger
import com.m7md.wallrotator.data.rotation.WallpaperRotator
import com.m7md.wallrotator.data.settings.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException
import kotlinx.coroutines.flow.first

@HiltWorker
class RotationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val settings: SettingsRepository,
    private val rotator: WallpaperRotator,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val rotation = settings.rotation.first()
        if (!rotation.enabled || rotation.trigger !is RotationTrigger.Every) return Result.success()
        return try {
            rotator.advance()
            Result.success()
        } catch (_: IOException) {
            Result.retry()
        }
    }
}
