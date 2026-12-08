package com.m7md.wallrotator.core.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** Process-wide scope that outlives screens (used by receivers and observers). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
