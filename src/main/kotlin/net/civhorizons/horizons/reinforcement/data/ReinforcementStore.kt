package net.civhorizons.horizons.reinforcement.data

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.ResourceType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import com.hypixel.hytale.server.core.util.FillerBlockUtil
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.component.CrackedSections
import net.civhorizons.horizons.reinforcement.hook.ReinforcementListener
import net.civhorizons.horizons.reinforcement.model.Protection
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.blocksAt
import net.civhorizons.horizons.util.sectionAt
import org.joml.Vector3i
import java.util.UUID

/**
 * Reads and writes reinforcements by world block position. Call only on the world thread, apart from [protectionAt].
 *
 * Reads come from the loaded sections' [BlockReinforcementSection]s. Every change is also queued for the database,
 * which saves it in the background.
 *
 * Positions are resolved to the origin of multi-block blocks (doors, chests, benches), so every part of the block
 * shares one reinforcement.
 */
@Suppress("TooManyFunctions")
class ReinforcementStore(
    private val sectionType: ComponentType<ChunkStore, BlockReinforcementSection>,
    private val crackedType: ResourceType<ChunkStore, CrackedSections>,
    private val writes: DatabaseWriter.Channel<BlockKey, ReinforcementChange>,
    private val listener: ReinforcementListener,
) {

    // Set from the shutdown thread while worlds still tick
    @Volatile
    private var closed = false

    /**
     * Refuse every change from now on
     */
    fun close() {
        closed = true
    }

    /**
     * A loaded block's section, its origin position, and the block type there.
     */
    class Location(
        val grid: ChunkGrid,
        val sectionRef: Ref<ChunkStore>,
        val origin: Vector3i,
        val blockType: BlockType?,
        val section: BlockReinforcementSection?,
        private val storeClosed: Boolean = false,
    ) {
        val isEmpty: Boolean get() = blockType == null || blockType.id == BlockType.EMPTY_KEY

        /**
         * The section's reinforcements haven't arrived from the database yet, or the server is shutting down and
         * changes can no longer be saved. Treat the block as protected: refuse anything that would break, open, or
         * reinforce it.
         */
        val isLoading: Boolean get() = storeClosed || section == null || section.isLoading

        val key: BlockKey get() = BlockKey(grid.world.worldConfig.uuid, origin.x, origin.y, origin.z)
    }

    /**
     * Resolve [position] to its block's origin, or null if that part of the world isn't loaded.
     */
    @Suppress("ReturnCount")
    fun locate(grid: ChunkGrid, position: Vector3i): Location? {
        val targetRef = grid.sectionAt(position) ?: return null
        val targetBlocks = grid.store.getComponent(targetRef, BlockSection.getComponentType()) ?: return null
        return targetBlocks.withOrigin(grid, targetRef, position.x, position.y, position.z) { originRef, x, y, z ->
            val originBlocks = originRef?.let { grid.store.getComponent(it, BlockSection.getComponentType()) }
                ?: return null
            val blockType = BlockType.getAssetMap().getAsset(originBlocks.get(x, y, z))
            val section = grid.store.getComponent(originRef, sectionType)
            Location(grid, originRef, Vector3i(x, y, z), blockType, section, closed)
        }
    }

    /**
     * The reinforcement on the block at [location], if any. Always null while [Location.isLoading], so check
     * that first.
     *
     * A reinforcement left on a block that is now empty, because something we can't intercept removed it
     * (fluids, fire, physics, commands), is dropped.
     */
    @Suppress("ReturnCount")
    fun get(location: Location): BlockReinforcement? {
        val section = location.section?.takeUnless { location.isLoading } ?: return null
        val origin = location.origin
        val reinforcement = section[origin.x, origin.y, origin.z] ?: return null
        if (location.isEmpty) {
            remove(location)
            return null
        }
        return reinforcement
    }

    /**
     * True if none of [positions] holds a reinforced block. False if one isn't loaded, so there's no telling.
     */
    fun isClear(grid: ChunkGrid, positions: Iterable<Vector3i>): Boolean =
        protectionAt(grid, positions) == Protection.NONE

    /**
     * How well the best protected block at any of [positions] is. One that isn't loaded counts as loading, unlike for
     * a single position.
     */
    fun protectionAt(grid: ChunkGrid, positions: Iterable<Vector3i>): Protection = positions.maxOfOrNull {
        val blocks = grid.blocksAt(it)
        when {
            blocks == null -> Protection.LOADING
            // Nothing to wait for where there is no block, even while reinforcements load
            blocks.get(it.x, it.y, it.z) == BlockType.EMPTY_ID -> Protection.NONE
            else -> protectionAt(grid, it.x, it.y, it.z)
        }
    } ?: Protection.NONE

    /**
     * Whether the block at [x], [y], [z] is reinforced, for the parts of the game that change blocks without an event.
     * Safe on any thread. Unlike [get], it leaves behind a reinforcement whose block is gone.
     *
     * A block that isn't in the world yet, because its section is still being generated, has no protection.
     */
    @Suppress("ReturnCount")
    fun protectionAt(grid: ChunkGrid, x: Int, y: Int, z: Int): Protection {
        if (!grid.isMainChunkGrid) return Protection.NONE
        val targetRef = sectionRef(grid, x, y, z) ?: return Protection.NONE
        val blocks = grid.store.getComponentConcurrent(targetRef, BlockSection.getComponentType())
            ?: return Protection.NONE
        if (closed) return Protection.LOADING

        return blocks.withOrigin(grid, targetRef, x, y, z) { originRef, originX, originY, originZ ->
            originRef?.let { grid.store.getComponentConcurrent(it, sectionType) }
                ?.protectionOf(originX, originY, originZ)
                ?: Protection.LOADING
        }
    }

    /**
     * Pass [use] the origin of the block at [x], [y], [z] in these blocks of the section [ref], and the section that is
     * in: null if it isn't loaded. Inline, since fluids ask on every tick.
     */
    private inline fun <T> BlockSection.withOrigin(
        grid: ChunkGrid,
        ref: Ref<ChunkStore>,
        x: Int,
        y: Int,
        z: Int,
        use: (originRef: Ref<ChunkStore>?, x: Int, y: Int, z: Int) -> T,
    ): T {
        val filler = getFiller(x, y, z)
        val originX = x - FillerBlockUtil.unpackX(filler)
        val originY = y - FillerBlockUtil.unpackY(filler)
        val originZ = z - FillerBlockUtil.unpackZ(filler)
        val originRef = if (filler == FillerBlockUtil.NO_FILLER) ref else sectionRef(grid, originX, originY, originZ)
        return use(originRef, originX, originY, originZ)
    }

    /**
     * True if the block at [key] is loaded and no longer reinforced to [group].
     *
     * For modules whose blocks work only while reinforced, to notice one removed by something we can't intercept.
     */
    fun hasLostReinforcement(grid: ChunkGrid, key: BlockKey, group: UUID): Boolean {
        val location = locate(grid, Vector3i(key.x, key.y, key.z)) ?: return false
        return !location.isLoading && get(location)?.group != group
    }

    /**
     * Set the reinforcement at [location]. Ignored while [Location.isLoading].
     */
    fun put(location: Location, reinforcement: BlockReinforcement) {
        val section = location.section?.takeUnless { location.isLoading } ?: return
        val origin = location.origin
        val previous = section[origin.x, origin.y, origin.z]
        section.put(origin.x, origin.y, origin.z, reinforcement)
        trackCracks(location, section)
        writes.enqueue(location.key, ReinforcementChange.Upsert(reinforcement.copy()))
        listener.onReinforced(location, reinforcement, previous)
    }

    @Suppress("ReturnCount")
    fun remove(location: Location): BlockReinforcement? {
        val section = location.section?.takeUnless { location.isLoading } ?: return null
        val origin = location.origin
        val removed = section.remove(origin.x, origin.y, origin.z) ?: return null
        writes.enqueue(location.key, ReinforcementChange.Delete)
        wake(location)
        listener.onRemoved(location, removed)
        return removed
    }

    /**
     * Have the game look at the block again, since its reinforcement may be all that was holding it up.
     */
    private fun wake(location: Location) {
        val store = location.grid.store
        val origin = location.origin
        val blocks = store.getComponent(location.sectionRef, BlockSection.getComponentType()) ?: return
        if (blocks.setTicking(origin.x, origin.y, origin.z, true)) {
            store.getComponent(location.sectionRef, ChunkSection.getComponentType())?.markNeedsSaving()
        }
    }

    /**
     * Save a reinforcement whose health was changed in place, and update the block's cracks to match.
     */
    fun markNeedsSaving(location: Location) {
        val section = location.section?.takeUnless { location.isLoading } ?: return
        val origin = location.origin
        val reinforcement = section[origin.x, origin.y, origin.z] ?: return
        section.markCracked(origin.x, origin.y, origin.z)
        trackCracks(location, section)
        writes.enqueue(location.key, ReinforcementChange.Upsert(reinforcement.copy()))
    }

    private fun trackCracks(location: Location, section: BlockReinforcementSection) =
        location.grid.store.getResource(crackedType).track(location.sectionRef, section)

    private fun sectionRef(grid: ChunkGrid, x: Int, y: Int, z: Int): Ref<ChunkStore>? =
        grid.getChunkSectionReferenceAtBlock(x, y, z)?.takeIf { it.isValid }
}
