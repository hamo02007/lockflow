package com.m7md.wallrotator.data.notifications

import android.app.Notification
import android.app.NotificationManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFilterTest {

    private val own = "com.m7md.wallrotator"

    private fun snapshot(
        packageName: String = "com.whatsapp",
        isOngoing: Boolean = false,
        isForegroundService: Boolean = false,
        isGroupSummary: Boolean = false,
        visibility: Int = Notification.VISIBILITY_PRIVATE,
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT,
        isAmbient: Boolean = false,
        category: String? = Notification.CATEGORY_MESSAGE,
    ) = NotificationSnapshot(
        packageName, isOngoing, isForegroundService, isGroupSummary, visibility, importance, isAmbient, category,
    )

    @Test fun regularMessageIsCounted() = assertTrue(NotificationFilter.isShownOnLockScreen(snapshot(), own))

    @Test fun silentLowImportanceIsCounted() =
        assertTrue(NotificationFilter.isShownOnLockScreen(snapshot(importance = NotificationManager.IMPORTANCE_LOW), own))

    @Test fun ownNotificationsIgnored() =
        assertFalse(NotificationFilter.isShownOnLockScreen(snapshot(packageName = own), own))

    @Test fun ongoingIgnored() = assertFalse(NotificationFilter.isShownOnLockScreen(snapshot(isOngoing = true), own))

    @Test fun foregroundServiceIgnored() =
        assertFalse(NotificationFilter.isShownOnLockScreen(snapshot(isForegroundService = true), own))

    @Test fun groupSummaryIgnored() =
        assertFalse(NotificationFilter.isShownOnLockScreen(snapshot(isGroupSummary = true), own))

    @Test fun secretVisibilityIgnored() =
        assertFalse(NotificationFilter.isShownOnLockScreen(snapshot(visibility = Notification.VISIBILITY_SECRET), own))

    @Test fun ambientIgnored() = assertFalse(NotificationFilter.isShownOnLockScreen(snapshot(isAmbient = true), own))

    @Test fun minImportanceIgnored() =
        assertFalse(NotificationFilter.isShownOnLockScreen(snapshot(importance = NotificationManager.IMPORTANCE_MIN), own))

    @Test fun mediaTransportIgnored() =
        assertFalse(NotificationFilter.isShownOnLockScreen(snapshot(category = Notification.CATEGORY_TRANSPORT), own))
}
