package net.civhorizons.horizons.reinforcement.event

import com.hypixel.hytale.event.IEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement

/**
 * A player looked at the reinforcement of a block in info mode. Fired on the world thread.
 */
class PlayerInspectReinforcementEvent(val player: PlayerRef, val reinforcement: BlockReinforcement) : IEvent<Void>
