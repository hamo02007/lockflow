package com.m7md.wallrotator.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.m7md.wallrotator.core.di.IoDispatcher
import com.m7md.wallrotator.data.notifications.NotificationRepository
import com.m7md.wallrotator.data.system.SystemStatusReader
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val reader: SystemStatusReader,
    private val notifications: NotificationRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val _state = MutableStateFlow<SetupUiState>(SetupUiState.Loading)
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    private val _effects = Channel<SetupEffect>(Channel.BUFFERED)
    val effects: Flow<SetupEffect> = _effects.receiveAsFlow()

    init {
        viewModelScope.launch {
            notifications.listenerConnected.collect { refresh() }
        }
    }

    fun onEvent(event: SetupEvent) {
        when (event) {
            SetupEvent.Refresh -> viewModelScope.launch { refresh() }
            is SetupEvent.Open -> viewModelScope.launch { _effects.send(SetupEffect.Launch(event.screen)) }
        }
    }

    private suspend fun refresh() {
        val status = withContext(io) { reader.read() }
        val connected = notifications.listenerConnected.value
        _state.update { SetupUiState.Ready(status = status, listenerConnected = connected) }
    }
}
