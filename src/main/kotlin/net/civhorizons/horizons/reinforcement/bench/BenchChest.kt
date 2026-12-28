package net.civhorizons.horizons.reinforcement.bench

import com.hypixel.hytale.server.core.inventory.container.DelegateItemContainer
import com.hypixel.hytale.server.core.inventory.container.ItemContainer
import com.hypixel.hytale.server.core.inventory.container.filter.FilterType
import com.hypixel.hytale.server.core.universe.world.World

/**
 * A chest as a bench sees it: items only come out, and only while [canOpen] holds. A queued craft can outlast the
 * player's access.
 */
class BenchChest(chest: ItemContainer, private val world: World, private val canOpen: () -> Boolean) :
    DelegateItemContainer<ItemContainer>(chest) {

    // Taking materials asks once per slot, several times over
    private var checkedAt: Long? = null
    private var open = false

    init {
        setGlobalFilter(FilterType.ALLOW_OUTPUT_ONLY)
    }

    fun isOpen(): Boolean {
        val tick = world.tick
        if (checkedAt != tick) {
            open = canOpen()
            checkedAt = tick
        }
        return open
    }

    override fun cantRemoveFromSlot(slot: Short): Boolean = !isOpen() || super.cantRemoveFromSlot(slot)
}
