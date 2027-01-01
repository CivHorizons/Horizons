package net.civhorizons.horizons.reinforcement.event

import com.hypixel.hytale.event.IEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore

/**
 * A player reinforced a block, or replaced its reinforcement. Fired on the world thread, after the change.
 *
 * @param replaced what was there before, as it was left, or null if the block wasn't reinforced
 */
class PlayerReinforceBlockEvent(
    val player: PlayerRef,
    val location: ReinforcementStore.Location,
    val reinforcement: BlockReinforcement,
    val replaced: BlockReinforcement? = null,
) : IEvent<Void>
