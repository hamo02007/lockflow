package com.m7md.wallrotator.ui.setup

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.m7md.wallrotator.engine.LockScreenWallpaperService
import com.m7md.wallrotator.notifications.NotificationAccess

/** Opens the system screen behind each setup step. Returns false when nothing could be opened. */
object SystemScreens {

    fun launch(context: Context, screen: SystemScreen): Boolean = when (screen) {
        SystemScreen.LIVE_WALLPAPER -> openFirst(
            context,
            Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(context, LockScreenWallpaperService::class.java),
            ),
            Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER),
        )
        SystemScreen.NOTIFICATION_ACCESS -> NotificationAccess.openSettings(context)
        SystemScreen.APP_DETAILS -> NotificationAccess.openAppDetails(context)
        SystemScreen.EXACT_ALARMS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            openFirst(
                context,
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri(context)),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context)),
            )
        } else {
            false
        }
        SystemScreen.BATTERY -> openFirst(
            context,
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(context)),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        )
    }

    private fun packageUri(context: Context): Uri = Uri.parse("package:${context.packageName}")

    private fun openFirst(context: Context, vararg intents: Intent): Boolean = intents.any { intent ->
        try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
