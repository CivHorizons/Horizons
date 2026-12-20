package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.reinforcement.component.BlockPos
import java.util.UUID

/**
 * What an Aegis field can stop a non-member doing.
 */
enum class AegisAction {
    // Placing any block
    PLACE,

    // Breaking a block that isn't reinforced. Reinforced blocks protect themselves.
    BREAK,

    // Reinforcing a block that isn't reinforced yet
    REINFORCE,

    // Placing or reinforcing an Aegis block
    AEGIS,
}

/**
 * An active Aegis. It exists only while its block is reinforced, and belongs to the reinforcement's group. A new one,
 * with a new [id] and full strength, is made each time the block is reinforced to a group.
 *
 * Mutable, and only touched on its world's thread. Hand the database writer a [copy].
 *
 * @param type the name of its type in [AegisConfig.types]
 * @param strength what is left of the field's strength. The field is down at zero.
 */
data class Aegis(
    val id: UUID,
    val type: String,
    val group: UUID,
    var strength: Float,
    val createdAt: Long,
)

/**
 * Where an Aegis is, across every world.
 */
data class AegisKey(val world: UUID, val x: Int, val y: Int, val z: Int) {
    val pos: BlockPos get() = BlockPos(x, y, z)
}

/**
 * An Aegis change waiting to be saved, keyed by position: whatever Aegis is at a position replaces any other there.
 */
sealed interface AegisChange {
    /**
     * @param aegis a copy nobody changes afterwards
     */
    data class Upsert(val aegis: Aegis) : AegisChange

    data object Delete : AegisChange
}
