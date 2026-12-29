package net.civhorizons.horizons.aegis.data

import net.civhorizons.horizons.aegis.model.AegisKind
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Which fields each player is in or has just left, to tell when they enter another.
 *
 * A group's fields of one kind count as one area. Its less protective kinds are part of that area too, so going from
 * a Frontier into a Citadel is entering, but going back out isn't.
 *
 * @param returnMillis how long a player has to be out of an area before coming back counts as entering again, so that
 * walking along an edge doesn't
 */
class FieldVisits(private val returnMillis: Long) {

    data class Area(val group: UUID, val kind: AegisKind)

    private class Visits(val world: UUID, val inside: Set<Area>, val lastInside: Map<Area, Long>)

    private val visits = ConcurrentHashMap<UUID, Visits>()

    /**
     * Note that [player] is in [areas] at [now], and return those they just entered. Those they are already in when
     * they arrive in [world] don't count.
     */
    fun update(player: UUID, world: UUID, areas: Set<Area>, now: Long): Set<Area> {
        val previous = visits[player]?.takeIf { it.world == world }
        val recent = previous?.lastInside.orEmpty()
            .filter { (area, last) -> area in previous?.inside.orEmpty() || now - last < returnMillis }
        visits[player] = Visits(world, areas, recent + areas.associateWith { now })
        if (previous == null) return emptySet()
        return areas.filterTo(HashSet()) { area ->
            recent.keys.none { it.group == area.group && it.kind >= area.kind }
        }
    }

    /**
     * Forget a player who has left.
     */
    fun forget(player: UUID) {
        visits.remove(player)
    }
}
