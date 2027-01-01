package net.civhorizons.horizons.reinforcement.data

import net.civhorizons.horizons.util.BlockKey
import java.util.concurrent.ConcurrentHashMap

/**
 * Where reinforcements were damaged in the last [delaySeconds].
 *
 * Kept by position rather than on the reinforcement, so taking the block away and placing it again doesn't clear it.
 * Only in memory, so a restart forgets it.
 */
class RecentDamage(delaySeconds: Float, private val now: () -> Long = System::nanoTime) {

    private val delayNanos = (delaySeconds * NANOS_PER_SECOND).toLong()
    private val damagedAt = ConcurrentHashMap<BlockKey, Long>()

    @Volatile
    private var prunedAt = now()

    fun record(key: BlockKey) {
        if (delayNanos <= 0L) return
        val at = now()
        damagedAt[key] = at
        // Most positions are never asked about again
        if (at - prunedAt >= delayNanos) {
            prunedAt = at
            damagedAt.values.removeIf { at - it >= delayNanos }
        }
    }

    operator fun contains(key: BlockKey): Boolean {
        val at = damagedAt[key] ?: return false
        return now() - at < delayNanos
    }

    fun forget(key: BlockKey) {
        damagedAt.remove(key)
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}
