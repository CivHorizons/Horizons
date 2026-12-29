package net.civhorizons.horizons.reinforcement.hook

import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore

/**
 * Told when a block gains, changes or loses its reinforcement. Called on the world thread, after the change.
 */
interface ReinforcementListener {
    /**
     * [location] now holds [reinforcement]. [previous] is what it held before, if anything.
     */
    fun onReinforced(
        location: ReinforcementStore.Location,
        reinforcement: BlockReinforcement,
        previous: BlockReinforcement?,
    )

    /**
     * [location] lost [removed]. The block itself may still be there.
     */
    fun onRemoved(location: ReinforcementStore.Location, removed: BlockReinforcement)
}
