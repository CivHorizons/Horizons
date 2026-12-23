package net.civhorizons.horizons.reinforcement.component

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Resource
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore

/**
 * The loaded sections of a world that have cracks to look after, as in [BlockReinforcementSection.hasCracks].
 *
 * Not thread safe. Only touch this on the world thread.
 */
class CrackedSections : Resource<ChunkStore> {

    private val sections = HashSet<Ref<ChunkStore>>()

    /**
     * Remember the section at [ref], if [section] has cracks.
     */
    fun track(ref: Ref<ChunkStore>, section: BlockReinforcementSection) {
        if (section.hasCracks) sections += ref
    }

    /**
     * Forget every section [action] returns false for.
     */
    fun retain(action: (Ref<ChunkStore>) -> Boolean) {
        if (sections.isNotEmpty()) sections.removeIf { !action(it) }
    }

    override fun clone(): CrackedSections = CrackedSections().also { it.sections += sections }
}
