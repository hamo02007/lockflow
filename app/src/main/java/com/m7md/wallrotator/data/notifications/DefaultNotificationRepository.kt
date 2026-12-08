package com.m7md.wallrotator.data.notifications

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Backed by MutableStateFlow<Int> (skill §4); only read-only flows leave the class. */
@Singleton
class DefaultNotificationRepository @Inject constructor() : NotificationRepository {

    private val mutableCount = MutableStateFlow(0)
    private val mutableConnected = MutableStateFlow(false)

    override val count: StateFlow<Int> = mutableCount.asStateFlow()
    override val listenerConnected: StateFlow<Boolean> = mutableConnected.asStateFlow()
    override val hasNotifications: Flow<Boolean> = mutableCount.map { it > 0 }.distinctUntilChanged()

    override fun onListenerConnected(initialCount: Int) {
        mutableConnected.update { true }
        mutableCount.update { initialCount.coerceAtLeast(0) }
    }

    override fun publishCount(count: Int) {
        mutableCount.update { count.coerceAtLeast(0) }
    }

    override fun onListenerDisconnected() {
        mutableConnected.update { false }
        mutableCount.update { 0 }
    }
}
