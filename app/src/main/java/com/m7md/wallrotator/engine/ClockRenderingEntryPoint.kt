package com.m7md.wallrotator.engine

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Lets the Compose live preview reuse the exact renderer the lock screen uses. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ClockRenderingEntryPoint {
    fun clockRenderer(): ClockRenderer
    fun clockFontProvider(): ClockFontProvider
}
