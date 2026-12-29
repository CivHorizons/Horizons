package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.ResourceType
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.system.tick.TickingSystem
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.modules.blockhealth.BlockHealthSection
import com.hypixel.hytale.server.core.modules.time.TimeResource
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.component.CrackedSections
import net.civhorizons.horizons.reinforcement.model.ReinforcementRules
import java.time.Instant

/**
 * Keeps the cracks on damaged reinforcements, by holding the block's own health at the reinforcement's remaining
 * fraction.
 *
 * Vanilla heals a block once its last hit is a few seconds old, and forgets its health when its state changes, such
 * as a door opening. There is no setting to stop that for one block, so its last hit is dated far in the future.
 */
class ReinforcementCrackSystem(
    private val sectionType: ComponentType<ChunkStore, BlockReinforcementSection>,
    private val crackedType: ResourceType<ChunkStore, CrackedSections>,
) : TickingSystem<ChunkStore>() {

    /*
     * Performance: cost grows with the damaged reinforcements in loaded sections, since each is checked every tick.
     * Blocks held here also never leave vanilla's own regeneration scan. Together, measured on a Ryzen 7 3800X with
     * Hytale 0.8.3: about 0.03 ms a tick for 500 damaged blocks, 0.6 ms for 10,000.
     *
     * Revisit if damaged blocks reach the thousands, or if Hytale adds per-block regeneration settings, which would
     * replace this system. Checking less often than every tick is the easy first saving.
     */
    override fun tick(dt: Float, systemIndex: Int, store: Store<ChunkStore>) {
        val now = store.externalData.world.entityStore.store.getResource(TimeResource.getResourceType()).now
        store.getResource(crackedType).retain { ref -> ref.isValid && tickSection(store, ref, now) }
    }

    /**
     * @return whether the section still has cracks to look after
     */
    @Suppress("ReturnCount")
    private fun tickSection(store: Store<ChunkStore>, ref: Ref<ChunkStore>, now: Instant): Boolean {
        val section = store.getComponent(ref, sectionType) ?: return false
        val health = store.getComponent(ref, BlockHealthSection.getComponentType()) ?: return false
        val blocks = store.getComponent(ref, BlockSection.getComponentType()) ?: return false
        section.retainCracks { index, reinforcement ->
            // A reinforcement can outlast its block, until it's next read
            blocks.get(index) != BlockType.EMPTY_ID && update(health, index, reinforcement, now)
        }
        return section.hasCracks
    }

    /**
     * @return whether the block's cracks still need looking after
     */
    private fun update(health: BlockHealthSection, index: Int, reinforcement: BlockReinforcement?, now: Instant) =
        when {
            reinforcement == null -> {
                // An ordinary block again, so vanilla may heal it
                if (health.isDamaged(index)) health.damage(index, 0f, now)
                false
            }

            !reinforcement.isDamaged -> {
                // Vanilla heals the last sliver on its next tick. Clearing the health instead wouldn't tell clients.
                if (health.isDamaged(index)) {
                    health.damage(index, health.getHealth(index) - ALMOST_FULL, now.minusSeconds(LONG_AGO_SECONDS))
                }
                false
            }

            else -> {
                // Only ever deepens the cracks: a member mining the block themselves takes its health lower than this
                val damage = ReinforcementRules.crackDamage(health.getHealth(index), reinforcement)
                if (damage > TOLERANCE) health.damage(index, damage, NEVER_HEAL)
                true
            }
        }

    private companion object {
        // Vanilla converts this to epoch milliseconds, which Instant.MAX overflows
        val NEVER_HEAL: Instant = Instant.parse("9999-01-01T00:00:00Z")

        const val TOLERANCE = 0.001f
        const val ALMOST_FULL = 0.999f
        const val LONG_AGO_SECONDS = 60L
    }
}
