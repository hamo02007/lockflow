package com.m7md.wallrotator.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe routes (@Serializable types, not string paths). */
@Serializable
data object LibraryDestination

@Serializable
data object ClockDestination

@Serializable
data object SetupDestination
