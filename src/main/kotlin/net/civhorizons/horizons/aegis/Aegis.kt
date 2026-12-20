package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.reinforcement.component.BlockPos
import java.util.UUID

/**
 * The three kinds of Aegis, each its own block. Their settings are in [AegisConfig].
 */
enum class AegisKind(val blockId: String) {
    // Claims wide land
    FRONTIER("Horizons_Aegis_Frontier"),

    // Protects a city
    CITADEL("Horizons_Aegis_Citadel"),

    // Protects a bunker or vault
    VAULT("Horizons_Aegis_Vault"),
    ;

    companion object {
        /**
         * The kind whose block is [blockId], or null if it isn't an Aegis block. Pass a base block, not a state:
         * see [net.civhorizons.horizons.world.shape.baseBlockId].
         */
        fun ofBlock(blockId: String?): AegisKind? = entries.firstOrNull { it.blockId == blockId }
    }
}

/**
 * What an Aegis field can stop a non-member doing.
 */
enum class AegisAction {
    // Placing any block
    PLACE,

    // Reinforcing a block that isn't reinforced yet
    REINFORCE,
}

/**
 * An active Aegis. It exists only while its block is reinforced, and belongs to the reinforcement's group. A new one,
 * with a new [id] and no damage, is made each time the block is reinforced to a group. It matures from [createdAt],
 * so its strength is below full while it is young: see [AegisRules.strength].
 *
 * Mutable, and only touched on its world's thread. Hand the database writer a [copy].
 *
 * @param damage the strength stopped attempts have worn off the field, taken from what it has grown to. The field is
 * down once that is all of it.
 */
data class Aegis(
    val id: UUID,
    val kind: AegisKind,
    val group: UUID,
    var damage: Float,
    var createdAt: Long,
) {
    // When the field last took wear, in epoch milliseconds. Kept only in memory, so a restart ends any cooldown.
    var lastWornAt: Long = 0L
}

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
