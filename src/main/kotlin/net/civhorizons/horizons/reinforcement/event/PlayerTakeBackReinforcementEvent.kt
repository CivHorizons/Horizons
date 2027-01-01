package net.civhorizons.horizons.reinforcement.event

import com.hypixel.hytale.event.IEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement

/**
 * A player broke a reinforced block of their own group's with bypass, which took its reinforcement away. Fired on the
 * world thread, after the change.
 */
class PlayerTakeBackReinforcementEvent(val player: PlayerRef, val reinforcement: BlockReinforcement) : IEvent<Void>
