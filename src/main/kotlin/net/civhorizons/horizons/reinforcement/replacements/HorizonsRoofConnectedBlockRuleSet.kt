package net.civhorizons.horizons.reinforcement.replacements

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.connectedblocks.ConnectedBlocksUtil.ConnectedBlockResult
import com.hypixel.hytale.server.core.universe.world.connectedblocks.builtin.RoofConnectedBlockRuleSet
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.connected.guardGrowth
import org.joml.Vector3i
import org.joml.Vector3ic
import java.util.Optional

/**
 * The game's rules for roofs, where shallow ones become a corner several blocks wide, and split up again. They leave
 * reinforced blocks as they are.
 */
class HorizonsRoofConnectedBlockRuleSet(
    private val reinforcements: ReinforcementService,
) : RoofConnectedBlockRuleSet() {

    override fun getConnectedBlockType(
        chunkGrid: ChunkGrid,
        coordinate: Vector3ic,
        blockType: BlockType,
        rotation: Int,
        placementNormal: Vector3ic,
        isPlacement: Boolean,
    ): Optional<ConnectedBlockResult> {
        val change = super.getConnectedBlockType(
            chunkGrid, coordinate, blockType, rotation, placementNormal, isPlacement,
        )
        return reinforcements.guardGrowth(chunkGrid, Vector3i(coordinate), blockType, rotation, change)
    }
}
