package net.civhorizons.horizons.reinforcement.connected

import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.connectedblocks.ConnectedBlocksUtil.ConnectedBlockResult
import com.hypixel.hytale.server.core.universe.world.connectedblocks.CustomTemplateConnectedBlockRuleSet
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import net.civhorizons.horizons.reinforcement.ReinforcementService
import org.joml.Vector3i
import org.joml.Vector3ic
import java.util.Optional

/**
 * The game's rules for blocks that join up from a template, like two small chests becoming a large one, or a door
 * turning to match the one beside it. They leave reinforced blocks as they are.
 */
class ReinforcementTemplateRuleSet(
    private val reinforcements: ReinforcementService,
) : CustomTemplateConnectedBlockRuleSet() {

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
        return reinforcements.unlessReinforced(chunkGrid, Vector3i(coordinate), blockType, rotation, change)
    }

    companion object {
        const val ID = "CustomTemplate"

        fun codec(reinforcements: ReinforcementService): BuilderCodec<ReinforcementTemplateRuleSet> =
            BuilderCodec.builder(
                ReinforcementTemplateRuleSet::class.java,
                { ReinforcementTemplateRuleSet(reinforcements) },
                CustomTemplateConnectedBlockRuleSet.CODEC,
            ).build()
    }
}
