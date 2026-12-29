package net.civhorizons.horizons.aegis

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import net.civhorizons.horizons.aegis.AegisConfig.AegisType
import net.civhorizons.horizons.aegis.data.AegisIndex
import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.horizons.aegis.model.AegisAction
import net.civhorizons.horizons.aegis.model.AegisChange
import net.civhorizons.horizons.aegis.model.AegisKind
import net.civhorizons.horizons.aegis.model.AegisRules
import net.civhorizons.horizons.aegis.ui.aegisTranslation
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.groups.GroupsService
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore
import net.civhorizons.horizons.reinforcement.hook.FlowGuard
import net.civhorizons.horizons.reinforcement.hook.ReinforcementGuard
import net.civhorizons.horizons.reinforcement.hook.ReinforcementListener
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.world.shape.baseBlockId
import org.joml.Vector3i
import java.util.UUID

/**
 * Aegis fields: which are where, and what they stop. Shared by the Aegis systems and pages.
 *
 * Every Aegis is in [index] from startup. Each world's are only touched on that world's thread, except to see whether
 * they stop a fluid.
 */
@Suppress("TooManyFunctions")
class AegisService(
    private val index: AegisIndex,
    private val writes: DatabaseWriter.Channel<BlockKey, AegisChange>,
    val groupsService: GroupsService,
    val reinforcements: ReinforcementStore,
    val config: AegisConfig,
) : ReinforcementListener, ReinforcementGuard, FlowGuard {

    /**
     * A field that stopped something: the one that took the wear, or the nearest if every field was cooling down.
     *
     * @param wentDown true if stopping it brought the field down
     */
    class Stopped(val key: BlockKey, val aegis: Aegis, val group: Group, val wentDown: Boolean)

    /**
     * Add the Aegis read from the database at startup.
     */
    fun load(loaded: Map<BlockKey, Aegis>) {
        val config = config
        loaded.forEach { (key, aegis) -> index.put(key, aegis, config.type(aegis.kind).radius) }
    }

    /**
     * The Aegis at [key], if there is one. Only touch it on its world's thread.
     */
    fun at(key: BlockKey): Aegis? = index[key]?.aegis

    /**
     * The Aegis at [key], if it is still the activation [id]. Only touch it on its world's thread.
     */
    fun find(key: BlockKey, id: UUID): Aegis? = at(key)?.takeIf { it.id == id }

    fun group(aegis: Aegis): Group? = groupsService.getGroup(aegis.group)?.takeUnless { it.deleted }

    /**
     * Every Aegis of [groups], in every world. Only change one on its own world's thread.
     */
    fun ofGroups(groups: Set<UUID>): List<AegisIndex.Entry> = index.ofGroups(groups)

    /**
     * Restore [items] repair items' worth of strength to the Aegis at [key], and save it.
     */
    fun repair(key: BlockKey, aegis: Aegis, items: Int) {
        AegisRules.repair(aegis, config.type(aegis.kind), items, System.currentTimeMillis())
        save(key, aegis)
    }

    /**
     * The same as [stop] for a block covering all of [footprint], as the message telling [player] why. Only the first
     * field it reaches into wears down.
     */
    fun refusal(grid: ChunkGrid, footprint: Set<Vector3i>, player: UUID?, action: AegisAction): Message? =
        footprint.firstNotNullOfOrNull { stop(grid, it, player, action) }
            ?.let { aegisTranslation("stopped.${action.name.lowercase()}").param("group", it.group.path) }

    /**
     * If a field stops [player] doing [action] at [position], wear it down and say which. Null if nothing stops them.
     *
     * When several fields would, the nearest pays, unless it is cooling down: then the next nearest does. If all of
     * them are, the attempt is still stopped, and none pays.
     */
    @Suppress("ReturnCount")
    fun stop(grid: ChunkGrid, position: Vector3i, player: UUID?, action: AegisAction): Stopped? {
        val world = grid.world.worldConfig.uuid
        val config = config
        val now = System.currentTimeMillis()
        val (x, y, z) = Triple(position.x, position.y, position.z)
        val (gone, candidates) = index.near(world, x, z).mapNotNull { entry ->
            val type = config.type(entry.aegis.kind)
            if (!AegisRules.contains(entry.key.pos, type, x, y, z)) return@mapNotNull null
            val group = groupsService.getGroup(entry.aegis.group) ?: return@mapNotNull null
            if (!AegisRules.isUp(entry.aegis, type, group, now)) return@mapNotNull null
            if (!AegisRules.stops(type, group, player, action)) return@mapNotNull null
            Candidate(entry, type, group)
        }.sortedBy { it.entry.key.distanceSquared(x, y, z) }
            .partition { reinforcements.hasLostReinforcement(grid, it.entry.key, it.entry.aegis.group) }
        gone.forEach { remove(it.entry.key) }

        val payer = candidates.firstOrNull { !AegisRules.coolingDown(it.entry.aegis, it.type, now) }
            ?: return candidates.firstOrNull()?.let {
                Stopped(it.entry.key, it.entry.aegis, it.group, wentDown = false)
            }
        val aegis = payer.entry.aegis
        val wentDown = AegisRules.wear(aegis, payer.type, action, now)
        save(payer.entry.key, aegis)
        return Stopped(payer.entry.key, aegis, payer.group, wentDown)
    }

    private class Candidate(val entry: AegisIndex.Entry, val type: AegisType, val group: Group)

    // Reinforcement decides ownership: an Aegis is active exactly while reinforced, and belongs to that group.

    override fun onReinforced(
        location: ReinforcementStore.Location,
        reinforcement: BlockReinforcement,
        previous: BlockReinforcement?,
    ) {
        val kind = AegisKind.ofBlock(baseBlockId(reinforcement.blockId)) ?: return
        activate(location.key, kind, reinforcement.group)
    }

    private fun activate(key: BlockKey, kind: AegisKind, group: UUID) {
        val type = config.type(kind)
        val existing = index[key]?.aegis
        // Reinforced again with another material: the field carries on as it was
        if (existing != null && existing.group == group && existing.kind == kind) return

        val aegis = Aegis(
            id = UUID.randomUUID(),
            kind = kind,
            group = group,
            damage = 0f,
            createdAt = System.currentTimeMillis(),
        )
        index.put(key, aegis, type.radius)
        save(key, aegis)
    }

    override fun onRemoved(location: ReinforcementStore.Location, removed: BlockReinforcement) =
        remove(location.key)

    private fun remove(key: BlockKey) {
        if (index.remove(key) != null) writes.enqueue(key, AegisChange.Delete)
    }

    // Fields that stop reinforcing refuse it here. Setting up an Aegis is reinforcing too.

    override fun reinforceRefusal(grid: ChunkGrid, footprint: Set<Vector3i>, player: UUID): Message? =
        refusal(grid, footprint, player, AegisAction.REINFORCE)

    // A block placed outside a field can still grow into it, and take its reinforcement along

    override fun growthRefusal(
        grid: ChunkGrid,
        gained: Set<Vector3i>,
        builder: UUID?,
        isReinforced: Boolean,
    ): Message? = listOfNotNull(AegisAction.PLACE, AegisAction.REINFORCE.takeIf { isReinforced })
        .firstNotNullOfOrNull { refusal(grid, gained, builder, it) }

    // Nobody is behind water that flows, so it costs the field nothing, and members' is stopped as well. Only the edge
    // stops it: water that is already inside flows on.

    override fun stopsFlow(grid: ChunkGrid, from: Vector3i, to: Vector3i): Boolean {
        val fields = if (grid.isMainChunkGrid) index.near(grid.world.worldConfig.uuid, to.x, to.z) else emptyList()
        return fields.any { entry ->
            val type = config.type(entry.aegis.kind)
            val center = entry.key.pos
            AegisAction.PLACE in type.stops &&
                AegisRules.contains(center, type, to.x, to.y, to.z) &&
                !AegisRules.contains(center, type, from.x, from.y, from.z) &&
                AegisRules.isUp(
                    entry.aegis, type, groupsService.getGroup(entry.aegis.group), System.currentTimeMillis(),
                )
        }
    }

    private fun save(key: BlockKey, aegis: Aegis) {
        writes.enqueue(key, AegisChange.Upsert(aegis.copy()))
    }

    private fun BlockKey.distanceSquared(x: Int, y: Int, z: Int): Long {
        val dx = (this.x - x).toLong()
        val dy = (this.y - y).toLong()
        val dz = (this.z - z).toLong()
        return dx * dx + dy * dy + dz * dz
    }
}
