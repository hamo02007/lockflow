package com.m7md.wallrotator.data.rotation

import com.m7md.wallrotator.core.model.RotationMode
import com.m7md.wallrotator.core.model.WallpaperId
import kotlin.random.Random

/**
 * SEQUENTIAL: the item after [current] in library order (wraps around).
 * SHUFFLE:    a random item not yet shown in this cycle; a new cycle never starts with the
 *             item that ended the previous one.
 */
object RotationPolicy {

    data class Decision(
        val next: WallpaperId,
        val shownInCycle: Set<WallpaperId>,
    )

    fun next(
        items: List<WallpaperId>,
        current: WallpaperId?,
        mode: RotationMode,
        shownInCycle: Set<WallpaperId>,
        random: Random,
    ): Decision? {
        if (items.isEmpty()) return null
        return when (mode) {
            RotationMode.SEQUENTIAL -> {
                val index = items.indexOf(current)
                Decision(next = items[(index + 1) % items.size], shownInCycle = emptySet())
            }
            RotationMode.SHUFFLE -> {
                val valid = shownInCycle.filterTo(LinkedHashSet()) { it in items }
                if (current != null && current in items) valid += current
                var pool = items.filter { it !in valid }
                if (pool.isEmpty()) {
                    valid.clear()
                    pool = items.filter { it != current }.ifEmpty { items }
                }
                val pick = pool[random.nextInt(pool.size)]
                valid += pick
                Decision(next = pick, shownInCycle = valid)
            }
        }
    }
}
