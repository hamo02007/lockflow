package com.m7md.wallrotator.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.m7md.wallrotator.core.model.LibraryLimits
import com.m7md.wallrotator.core.model.RotationTrigger
import com.m7md.wallrotator.core.time.TimeSource
import com.m7md.wallrotator.data.library.WallpaperLibrary
import com.m7md.wallrotator.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * >= 15 min → WorkManager periodic work; < 15 min → AlarmManager; OnScreenOn → engine only.
 * Alarms use RTC (not RTC_WAKEUP): the device is never woken for a wallpaper nobody sees;
 * the engine catches up with WallpaperRotator.isDue() as soon as it becomes visible.
 */
@Singleton
class RotationScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val library: WallpaperLibrary,
    private val time: TimeSource,
) {
    private val mutex = Mutex()

    private val alarmManager: AlarmManager
        get() = context.getSystemService(AlarmManager::class.java)

    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    fun canScheduleExactAlarms(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    suspend fun reschedule(resetTimer: Boolean) {
        mutex.withLock {
            val rotation = settings.rotation.first()
            val itemCount = library.items.first().size
            val trigger = rotation.trigger

            if (!rotation.enabled || itemCount < LibraryLimits.MIN_ITEMS || trigger !is RotationTrigger.Every) {
                cancelAlarm()
                cancelWork()
                settings.setNextRotationAt(0L)
            } else {
                val now = time.nowMillis()
                val intervalMs = trigger.minutes * MILLIS_PER_MINUTE
                val stored = settings.nextRotationAt.first()
                val next = if (!resetTimer && stored > now) stored else now + intervalMs
                settings.setNextRotationAt(next)

                if (trigger.minutes >= RotationTrigger.Every.WORK_MANAGER_THRESHOLD) {
                    cancelAlarm()
                    enqueueWork(
                        minutes = trigger.minutes,
                        initialDelayMs = next - now,
                        policy = if (resetTimer) {
                            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE
                        } else {
                            ExistingPeriodicWorkPolicy.UPDATE
                        },
                    )
                } else {
                    cancelWork()
                    setAlarm(next)
                }
            }
        }
    }

    private fun enqueueWork(minutes: Int, initialDelayMs: Long, policy: ExistingPeriodicWorkPolicy) {
        val request = PeriodicWorkRequestBuilder<RotationWorker>(minutes.toLong(), TimeUnit.MINUTES)
            .setInitialDelay(initialDelayMs.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .addTag(WORK_TAG)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, policy, request)
    }

    private fun cancelWork() {
        workManager.cancelUniqueWork(WORK_NAME)
    }

    private fun setAlarm(triggerAtMillis: Long) {
        val pending = alarmPendingIntent()
        try {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pending)
        }
    }

    private fun cancelAlarm() {
        alarmManager.cancel(alarmPendingIntent())
    }

    private fun alarmPendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        ALARM_REQUEST_CODE,
        Intent(context, RotationAlarmReceiver::class.java).setAction(RotationAlarmReceiver.ACTION_ROTATE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val WORK_NAME = "lockflow_rotation"
        const val WORK_TAG = "rotation"
        const val ALARM_REQUEST_CODE = 4201
        const val MILLIS_PER_MINUTE = 60_000L
    }
}
