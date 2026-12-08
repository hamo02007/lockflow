package com.m7md.wallrotator.ui.clock

import app.cash.turbine.test
import com.m7md.wallrotator.core.model.ClockLayout
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.testing.FakeSettingsRepository
import com.m7md.wallrotator.testing.FakeWallpaperLibrary
import com.m7md.wallrotator.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClockViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun loadsPersistedSettings() = runTest(mainRule.dispatcher) {
        val settings = FakeSettingsRepository().apply {
            clockState.value = ClockSettings(layout = ClockLayout.ANALOG_CLASSIC)
        }
        val viewModel = ClockViewModel(settings, FakeWallpaperLibrary(), backgroundScope)

        viewModel.state.test {
            assertEquals(ClockUiState.Loading, awaitItem())
            val ready = awaitItem() as ClockUiState.Ready
            assertEquals(ClockLayout.ANALOG_CLASSIC, ready.settings.layout)
            assertFalse(ready.hasPendingWrite)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun sliderEditIsInstantAndPersistedAfterDebounce() = runTest(mainRule.dispatcher) {
        val settings = FakeSettingsRepository()
        val viewModel = ClockViewModel(settings, FakeWallpaperLibrary(), backgroundScope)
        runCurrent()

        viewModel.onEvent(ClockEvent.SizeChanged(1.4f))
        val edited = viewModel.state.value as ClockUiState.Ready
        assertEquals(1.4f, edited.settings.sizeScale, 0.0001f)
        assertTrue(edited.hasPendingWrite)
        assertEquals(0, settings.clockWrites)

        advanceTimeBy(ClockViewModel.PERSIST_DEBOUNCE_MS + 1)
        runCurrent()

        assertEquals(1, settings.clockWrites)
        assertEquals(1.4f, settings.clockState.value.sizeScale, 0.0001f)
        assertFalse((viewModel.state.value as ClockUiState.Ready).hasPendingWrite)
    }

    @Test
    fun rapidEditsAreCoalescedIntoOneWrite() = runTest(mainRule.dispatcher) {
        val settings = FakeSettingsRepository()
        val viewModel = ClockViewModel(settings, FakeWallpaperLibrary(), backgroundScope)
        runCurrent()

        listOf(0.6f, 0.8f, 1.1f, 1.3f).forEach { viewModel.onEvent(ClockEvent.SizeChanged(it)) }
        advanceTimeBy(ClockViewModel.PERSIST_DEBOUNCE_MS + 1)
        runCurrent()

        assertEquals(1, settings.clockWrites)
        assertEquals(1.3f, settings.clockState.value.sizeScale, 0.0001f)
    }

    @Test
    fun valuesAreClampedToValidRange() = runTest(mainRule.dispatcher) {
        val viewModel = ClockViewModel(FakeSettingsRepository(), FakeWallpaperLibrary(), backgroundScope)
        runCurrent()

        viewModel.onEvent(ClockEvent.StretchChanged(9f))
        val ready = viewModel.state.value as ClockUiState.Ready
        assertEquals(ClockSettings.STRETCH_MAX, ready.settings.stretch, 0.0001f)
    }
}
