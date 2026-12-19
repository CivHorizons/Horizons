package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.database.SectionPos
import net.civhorizons.horizons.reinforcement.component.BlockPos
import java.util.UUID

/**
 * The two surveillance blocks. A Sentry only alerts; a Sentinel alerts and keeps a log.
 */
enum class SurveillanceKind(val blockId: String) {
    SENTRY("Horizons_Sentry"),
    SENTINEL("Horizons_Sentinel"),
    ;

    companion object {
        fun ofBlock(blockId: String?): SurveillanceKind? = entries.firstOrNull { it.blockId == blockId }
    }
}

/**
 * An active Sentry or Sentinel. It exists only while its block is reinforced, and belongs to the reinforcement's
 * group. A new one, with a new [id], is made each time the block is reinforced to a group, so nothing carries over to
 * whoever captures it.
 *
 * Mutable, and only touched on the world thread. Hand the database writer a [copy].
 *
 * @param lastMemberVisit epoch milliseconds when a member of [group] was last in range
 * @param lastSavedVisit the [lastMemberVisit] last saved to the database. Not saved itself.
 */
data class SurveillanceBlock(
    val id: UUID,
    val kind: SurveillanceKind,
    val group: UUID,
    var name: String,
    var lastMemberVisit: Long,
    val createdAt: Long,
    var lastSavedVisit: Long = lastMemberVisit,
)

/**
 * Where a surveillance block is, across every world.
 */
data class SurveillanceKey(val world: UUID, val x: Int, val y: Int, val z: Int) {
    val section: SectionPos get() = SectionPos.of(x, y, z)
    val pos: BlockPos get() = BlockPos(x, y, z)
}

/**
 * A surveillance block change waiting to be saved, keyed by position: whatever block is at a position replaces any
 * other there.
 */
sealed interface SurveillanceChange {
    /**
     * @param block a copy nobody changes afterwards
     */
    data class Upsert(val block: SurveillanceBlock) : SurveillanceChange

    data object Delete : SurveillanceChange
}

/**
 * What a Sentinel can log.
 */
enum class LogAction {
    ENTER,
    EXIT,
    BREAK,
    PLACE,
    OPEN_CONTAINER,
    KILL,
    DEATH,
}

/**
 * One thing a Sentinel saw.
 *
 * @param at epoch milliseconds
 * @param detail more about it: a block or item id, or the other party's name. See [LogDetail].
 */
data class LogEntry(
    val id: UUID,
    val block: UUID,
    val at: Long,
    val player: UUID?,
    val username: String?,
    val action: LogAction,
    val x: Int,
    val y: Int,
    val z: Int,
    val detail: String?,
)

/**
 * A group whose Sentries and Sentinels a player hears no alerts from.
 */
data class Mute(val player: UUID, val group: UUID)
