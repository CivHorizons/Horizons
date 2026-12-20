package net.civhorizons.horizons.aegis

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import net.civhorizons.horizons.aegis.AegisConfig.AegisType
import net.civhorizons.horizons.database.DatabaseWriter
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.groups.GroupsAPI
import net.civhorizons.horizons.reinforcement.ReinforcementGuard
import net.civhorizons.horizons.reinforcement.ReinforcementListener
import net.civhorizons.horizons.reinforcement.ReinforcementStore
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import org.joml.Vector3i
import net.civhorizons.horizons.world.shape.baseBlockId
import java.util.UUID

/**
 * Aegis fields: which are where, and what they stop. Shared by the Aegis systems and pages.
 *
 * Every Aegis is in [index] from startup. Each world's are only touched on that world's thread.
 */
@Suppress("TooManyFunctions")
class AegisService(
    private val index: AegisIndex,
    private val writes: DatabaseWriter.Channel<AegisKey, AegisChange>,
    val groupsApi: GroupsAPI,
    val reinforcements: ReinforcementStore,
    private val configSupplier: () -> AegisConfig,
) : ReinforcementListener, ReinforcementGuard {

    val config: AegisConfig get() = configSupplier()

    /**
     * A field that stopped something: the one that took the wear, or the nearest if every field was cooling down.
     *
     * @param wentDown true if stopping it brought the field down
     */
    class Stopped(val key: AegisKey, val aegis: Aegis, val group: Group, val wentDown: Boolean)

    /**
     * Add the Aegis read from the database at startup.
     */
    fun load(loaded: Map<AegisKey, Aegis>) {
        val config = config
        loaded.forEach { (key, aegis) -> index.put(key, aegis, config.type(aegis.kind).radius) }
    }

    /**
     * The Aegis at [key], if there is one. Only touch it on its world's thread.
     */
    fun at(key: AegisKey): Aegis? = index[key]?.aegis

    /**
     * The Aegis at [key], if it is still the activation [id]. Only touch it on its world's thread.
     */
    fun find(key: AegisKey, id: UUID): Aegis? = at(key)?.takeIf { it.id == id }

    fun group(aegis: Aegis): Group? = groupsApi.getGroup(aegis.group)?.takeUnless { it.deleted }

    /**
     * Every Aegis of [groups], in every world. Only change one on its own world's thread.
     */
    fun ofGroups(groups: Set<UUID>): List<AegisIndex.Entry> = index.ofGroups(groups)

    /**
     * Restore [items] repair items' worth of strength to the Aegis at [key], and save it.
     */
    fun repair(key: AegisKey, aegis: Aegis, items: Int) {
        AegisRules.repair(aegis, config.type(aegis.kind), items, System.currentTimeMillis())
        save(key, aegis)
    }

    /**
     * If a field stops [player] doing [action] at [position], wear it down and say which. Null if nothing stops them.
     *
     * When several fields would, the nearest pays, unless it is cooling down: then the next nearest does. If all of
     * them are, the attempt is still stopped, and none pays.
     */
    @Suppress("ReturnCount")
    fun stop(grid: ChunkGrid, position: Vector3i, player: UUID, action: AegisAction): Stopped? {
        val world = grid.world.worldConfig.uuid
        val config = config
        val now = System.currentTimeMillis()
        val (x, y, z) = Triple(position.x, position.y, position.z)
        val candidates = index.near(world, x, z).mapNotNull { entry ->
            val type = config.type(entry.aegis.kind)
            if (!AegisRules.contains(entry.key.pos, type, x, y, z)) return@mapNotNull null
            val group = groupsApi.getGroup(entry.aegis.group) ?: return@mapNotNull null
            if (!AegisRules.isUp(entry.aegis, type, group, now)) return@mapNotNull null
            if (!AegisRules.stops(type, group, player, action)) return@mapNotNull null
            Candidate(entry, type, group)
        }.sortedBy { it.entry.key.distanceSquared(x, y, z) }
            .filter { stillThere(grid, it.entry) }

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

    /**
     * True unless the Aegis's block is loaded and has lost its reinforcement, such as a block removed by something
     * reinforcement couldn't see. Such an Aegis is removed.
     */
    @Suppress("ReturnCount")
    private fun stillThere(grid: ChunkGrid, entry: AegisIndex.Entry): Boolean {
        val key = entry.key
        val location = reinforcements.locate(grid, Vector3i(key.x, key.y, key.z)) ?: return true
        if (location.isLoading) return true
        // Reading drops a reinforcement left on an empty block, which removes the Aegis through [onRemoved]
        val reinforcement = reinforcements.get(location)
        if (reinforcement != null && reinforcement.group == entry.aegis.group) return true
        if (index.remove(key) != null) writes.enqueue(key, AegisChange.Delete)
        return false
    }

    /**
     * The message telling [player] that [stopped] kept them from doing [action].
     */
    fun stoppedMessage(stopped: Stopped, action: AegisAction): Message =
        aegisTranslation("stopped.${action.name.lowercase()}").param("group", stopped.group.name)

    // Reinforcement decides ownership: an Aegis is active exactly while reinforced, and belongs to that group.

    override fun onReinforced(
        location: ReinforcementStore.Location,
        reinforcement: BlockReinforcement,
        previous: BlockReinforcement?,
    ) {
        // Fortify reinforces before the block is placed, so the block type comes from the reinforcement
        val kind = AegisKind.ofBlock(baseBlockId(reinforcement.blockId)) ?: return
        if (baseBlockId(location.blockType?.id) == kind.blockId) {
            activate(keyOf(location), kind, reinforcement.group)
        } else {
            activateOncePlaced(location.grid, Vector3i(location.origin), kind, reinforcement.group)
        }
    }

    /**
     * Raise the field of [kind] at [origin] once the block's placement is done, if the block is there and still
     * reinforced to [group]. A cancelled placement leaves the spot empty, and reading drops its reinforcement.
     */
    private fun activateOncePlaced(grid: ChunkGrid, origin: Vector3i, kind: AegisKind, group: UUID) {
        grid.world.execute {
            val location = reinforcements.locate(grid, origin)?.takeUnless { it.isLoading }
            val reinforcement = location?.let(reinforcements::get)
            val placed = location != null && baseBlockId(location.blockType?.id) == kind.blockId
            if (placed && reinforcement?.group == group) activate(keyOf(location!!), kind, group)
        }
    }

    private fun activate(key: AegisKey, kind: AegisKind, group: UUID) {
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

    override fun onRemoved(location: ReinforcementStore.Location, removed: BlockReinforcement) {
        val key = keyOf(location)
        if (index.remove(key) != null) writes.enqueue(key, AegisChange.Delete)
    }

    // Fields that stop reinforcing refuse it before reinforcement takes the player's material. Setting up an Aegis is
    // reinforcing too.

    override fun refuse(location: ReinforcementStore.Location, blockId: String?, player: PlayerRef): Message? =
        stop(location.grid, location.origin, player.uuid, AegisAction.REINFORCE)
            ?.let { stoppedMessage(it, AegisAction.REINFORCE) }

    private fun save(key: AegisKey, aegis: Aegis) {
        writes.enqueue(key, AegisChange.Upsert(aegis.copy()))
    }

    private fun keyOf(location: ReinforcementStore.Location): AegisKey {
        val key = location.key
        return AegisKey(key.world, key.x, key.y, key.z)
    }

    private fun AegisKey.distanceSquared(x: Int, y: Int, z: Int): Long {
        val dx = (this.x - x).toLong()
        val dy = (this.y - y).toLong()
        val dz = (this.z - z).toLong()
        return dx * dx + dy * dy + dz * dz
    }
}
