package com.m7md.wallrotator.data.rotation

import com.m7md.wallrotator.core.model.RotationMode
import com.m7md.wallrotator.core.model.WallpaperId
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RotationPolicyTest {

    private val ids = (1..5).map { WallpaperId("id$it") }

    @Test
    fun emptyLibraryReturnsNull() {
        assertNull(RotationPolicy.next(emptyList(), null, RotationMode.SEQUENTIAL, emptySet(), Random(1)))
    }

    @Test
    fun sequentialStartsAtFirstWhenCurrentUnknown() {
        val d = RotationPolicy.next(ids, null, RotationMode.SEQUENTIAL, emptySet(), Random(1))
        assertEquals(ids[0], d?.next)
    }

    @Test
    fun sequentialFollowsOrderAndWraps() {
        var current: WallpaperId? = ids.last()
        val seen = mutableListOf<WallpaperId>()
        repeat(ids.size) {
            val d = requireNotNull(RotationPolicy.next(ids, current, RotationMode.SEQUENTIAL, emptySet(), Random(1)))
            seen += d.next
            current = d.next
        }
        assertEquals(ids, seen)
    }

    @Test
    fun shuffleShowsEveryItemOncePerCycle() {
        val random = Random(42)
        var current: WallpaperId? = null
        var bag = emptySet<WallpaperId>()
        repeat(20) { cycle ->
            val shown = mutableListOf<WallpaperId>()
            repeat(ids.size) {
                val d = requireNotNull(RotationPolicy.next(ids, current, RotationMode.SHUFFLE, bag, random))
                shown += d.next
                current = d.next
                bag = d.shownInCycle
            }
            if (cycle > 0) {
                assertEquals("cycle $cycle repeated an item: $shown", ids.toSet(), shown.toSet())
            }
        }
    }

    @Test
    fun newShuffleCycleNeverRepeatsLastItem() {
        val random = Random(7)
        repeat(200) {
            val last = ids[random.nextInt(ids.size)]
            val d = requireNotNull(RotationPolicy.next(ids, last, RotationMode.SHUFFLE, ids.toSet(), random))
            assertNotEquals(last, d.next)
            assertTrue(d.shownInCycle == setOf(d.next))
        }
    }

    @Test
    fun singleItemShuffleKeepsThatItem() {
        val one = listOf(WallpaperId("only"))
        val d = RotationPolicy.next(one, one[0], RotationMode.SHUFFLE, one.toSet(), Random(3))
        assertEquals(one[0], d?.next)
    }
}
