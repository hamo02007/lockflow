package com.m7md.wallrotator.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockSpringTest {

    @Test
    fun springSettlesOnTarget() {
        val spring = ClockSpring(stiffness = 260f, dampingRatio = 0.62f)
        spring.target = 1f
        repeat(240) { spring.step(1f / 60f) }
        assertTrue(spring.isSettled)
        assertEquals(1f, spring.value, 0.0001f)
    }

    @Test
    fun underDampedSpringOvershoots() {
        val spring = ClockSpring(stiffness = 260f, dampingRatio = 0.62f)
        spring.target = 1f
        var max = 0f
        repeat(120) {
            spring.step(1f / 60f)
            max = maxOf(max, spring.value)
        }
        assertTrue("expected overshoot, max=$max", max > 1f)
    }

    @Test
    fun criticallyDampedSpringNeverOvershoots() {
        val spring = ClockSpring(stiffness = 320f, dampingRatio = 1f)
        spring.target = 1f
        repeat(240) {
            spring.step(1f / 60f)
            assertTrue(spring.value <= 1.0001f)
        }
    }

    @Test
    fun snapAndFinishStopMotion() {
        val spring = ClockSpring(stiffness = 260f, dampingRatio = 0.62f)
        spring.target = 1f
        spring.step(1f / 60f)
        spring.finish()
        assertEquals(1f, spring.value, 0f)
        assertFalse(spring.step(1f / 60f))
        spring.snapTo(0.3f)
        assertEquals(0.3f, spring.target, 0f)
        assertTrue(spring.isSettled)
    }

    @Test
    fun longFrameGapStaysStable() {
        val spring = ClockSpring(stiffness = 260f, dampingRatio = 0.62f)
        spring.target = 1f
        spring.step(5f) // clamped internally — must not explode
        assertTrue(spring.value.isFinite())
        assertTrue(spring.value in -1f..3f)
    }
}
