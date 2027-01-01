package net.civhorizons.horizons.reinforcement.event

import com.hypixel.hytale.event.IEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore

/**
 * A player reinforced a block, or replaced its reinforcement. Fired on the world thread, after the change.
 */
class PlayerReinforceBlockEvent(
    val player: PlayerRef,
    val location: ReinforcementStore.Location,
    val reinforcement: BlockReinforcement,
) : IEvent<Void>
