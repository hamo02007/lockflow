package com.m7md.wallrotator.data.notifications

import android.app.Notification
import android.app.NotificationManager

data class NotificationSnapshot(
    val packageName: String,
    val isOngoing: Boolean,
    val isForegroundService: Boolean,
    val isGroupSummary: Boolean,
    val visibility: Int,
    val importance: Int,
    val isAmbient: Boolean,
    val category: String?,
)

/** Counts only notifications that really take space on the lock screen. */
object NotificationFilter {

    fun isShownOnLockScreen(n: NotificationSnapshot, ownPackage: String): Boolean = when {
        n.packageName == ownPackage -> false
        n.isOngoing || n.isForegroundService -> false
        n.isGroupSummary -> false
        n.visibility == Notification.VISIBILITY_SECRET -> false
        n.isAmbient -> false
        n.importance == NotificationManager.IMPORTANCE_NONE -> false
        n.importance == NotificationManager.IMPORTANCE_MIN -> false
        n.category == Notification.CATEGORY_TRANSPORT -> false
        else -> true
    }
}
