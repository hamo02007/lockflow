package com.m7md.wallrotator.core.time

/** Wall-clock abstraction so time-dependent logic can be tested with fakes. */
fun interface TimeSource {
    fun nowMillis(): Long
}
