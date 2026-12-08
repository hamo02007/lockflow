package com.m7md.wallrotator.data.system

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.Immutable
import com.m7md.wallrotator.engine.LockScreenWallpaperService
import com.m7md.wallrotator.notifications.NotificationAccess
import com.m7md.wallrotator.scheduler.RotationScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class LockScreenStatus { ACTIVE, INACTIVE, UNKNOWN }

@Immutable
data class SystemStatus(
    val liveWallpaperHome: Boolean,
    val liveWallpaperLock: LockScreenStatus,
    val notificationAccess: Boolean,
    val exactAlarmsRequired: Boolean,
    val exactAlarmsAllowed: Boolean,
    val batteryUnrestricted: Boolean,
)

/** Reads the device state behind every step of the setup screen. Blocking binder calls → IO. */
@Singleton
class SystemStatusReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scheduler: RotationScheduler,
) {
    private val component = ComponentName(context, LockScreenWallpaperService::class.java)

    fun read(): SystemStatus {
        val wallpaperManager = WallpaperManager.getInstance(context)
        val home = runCatching { wallpaperManager.wallpaperInfo?.component == component }.getOrDefault(false)
        return SystemStatus(
            liveWallpaperHome = home,
            liveWallpaperLock = lockStatus(wallpaperManager, home),
            notificationAccess = NotificationAccess.isGranted(context),
            exactAlarmsRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            exactAlarmsAllowed = scheduler.canScheduleExactAlarms(),
            batteryUnrestricted = context.getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(context.packageName) == true,
        )
    }

    /**
     * A lock screen without its own wallpaper id shares the home wallpaper.
     * Android 14+ can report a separate lock-screen live wallpaper directly.
     */
    private fun lockStatus(wallpaperManager: WallpaperManager, home: Boolean): LockScreenStatus {
        val sharesHome = runCatching { wallpaperManager.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0 }.getOrNull()
        if (sharesHome == true) return if (home) LockScreenStatus.ACTIVE else LockScreenStatus.INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val lockInfo = runCatching { wallpaperManager.getWallpaperInfo(WallpaperManager.FLAG_LOCK) }.getOrNull()
            return if (lockInfo?.component == component) LockScreenStatus.ACTIVE else LockScreenStatus.INACTIVE
        }
        return if (sharesHome == false) LockScreenStatus.INACTIVE else LockScreenStatus.UNKNOWN
    }
}
