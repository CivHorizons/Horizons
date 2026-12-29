package net.civhorizons.horizons.surveillance

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.Universe
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.groups.GroupsService
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore
import net.civhorizons.horizons.reinforcement.hook.ReinforcementListener
import net.civhorizons.horizons.surveillance.component.SurveillanceSection
import net.civhorizons.horizons.surveillance.data.ListedBlock
import net.civhorizons.horizons.surveillance.data.SurveillanceRepository
import net.civhorizons.horizons.surveillance.model.LogAction
import net.civhorizons.horizons.surveillance.model.LogEntry
import net.civhorizons.horizons.surveillance.model.Mute
import net.civhorizons.horizons.surveillance.model.SurveillanceBlock
import net.civhorizons.horizons.surveillance.model.SurveillanceChange
import net.civhorizons.horizons.surveillance.model.SurveillanceKind
import net.civhorizons.horizons.surveillance.model.SurveillanceRules
import net.civhorizons.horizons.surveillance.model.SurveillanceRules.State
import net.civhorizons.horizons.surveillance.ui.surveillanceTranslation
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.BlockPos
import net.civhorizons.horizons.util.SectionPos
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

/**
 * Sentries and Sentinels: which are where, what they see, and who hears about it. Shared by the surveillance systems.
 *
 * Blocks are read from loaded [SurveillanceSection]s and only touched on their world's thread. Mutes and alert
 * cooldowns span worlds, so they are concurrent.
 */
// Guard clauses read as the conditions for each effect
@Suppress("TooManyFunctions", "ReturnCount")
class SurveillanceService(
    private val sectionType: ComponentType<ChunkStore, SurveillanceSection>,
    private val blockWrites: DatabaseWriter.Channel<BlockKey, SurveillanceChange>,
    private val logWrites: DatabaseWriter.Channel<UUID, LogEntry>,
    private val muteWrites: DatabaseWriter.Channel<Mute, Boolean>,
    private val repository: SurveillanceRepository,
    private val executor: Executor,
    val groupsService: GroupsService,
    val reinforcements: ReinforcementStore,
    val config: SurveillanceConfig,
) : ReinforcementListener {

    private val mutes: MutableSet<Mute> = ConcurrentHashMap.newKeySet()

    // When each player last set off an alert from each block
    private val lastAlerts = ConcurrentHashMap<AlertKey, Long>()

    private data class AlertKey(val player: UUID, val block: UUID)

    /**
     * A loaded block, with where it is.
     */
    class Found(val key: BlockKey, val block: SurveillanceBlock) {
        val pos: BlockPos get() = key.pos
    }

    fun loadMutes(loaded: Set<Mute>) {
        mutes.addAll(loaded)
    }

    /**
     * The loaded blocks in range of world position [x], [y], [z]. Any found to be gone are removed.
     */
    fun inRange(world: World, x: Int, y: Int, z: Int): List<Found> {
        val config = config
        val worldId = world.worldConfig.uuid
        return sectionsAround(world, x, y, z, config.maxRadius).flatMap { section ->
            val (gone, active) = section.entries
                .filter { (pos, block) -> SurveillanceRules.contains(pos, config.radius(block.kind), x, y, z) }
                .map { (pos, block) -> Found(BlockKey(worldId, pos.x, pos.y, pos.z), block) }
                .partition { reinforcements.hasLostReinforcement(world.chunkStore, it.key, it.block.group) }
            gone.forEach { remove(section, it.key) }
            active
        }
    }

    /**
     * The loaded, ready sections within [reach] blocks of [x], [y], [z].
     */
    private fun sectionsAround(world: World, x: Int, y: Int, z: Int, reach: Int): List<SurveillanceSection> {
        val from = SectionPos.of(x - reach, y - reach, z - reach)
        val to = SectionPos.of(x + reach, y + reach, z + reach)
        val grid = world.chunkStore
        val sections = ArrayList<SurveillanceSection>()
        for (sx in from.x..to.x) for (sy in from.y..to.y) for (sz in from.z..to.z) {
            grid.getChunkSectionReference(sx, sy, sz)
                ?.takeIf { it.isValid }
                ?.let { grid.store.getComponent(it, sectionType) }
                ?.takeUnless { it.isLoading }
                ?.let(sections::add)
        }
        return sections
    }

    /**
     * The active block at [location], if any.
     */
    fun at(location: ReinforcementStore.Location): Found? {
        val section = location.grid.store.getComponent(location.sectionRef, sectionType) ?: return null
        val key = location.key
        val block = section[key.pos] ?: return null
        return Found(key, block)
    }

    /**
     * The block at [key] in [world], if it's loaded and still the activation [id].
     */
    fun find(world: World, key: BlockKey, id: UUID): Found? {
        val section = key.section
        val ref = world.chunkStore.getChunkSectionReference(section.x, section.y, section.z)?.takeIf { it.isValid }
            ?: return null
        val block = world.chunkStore.store.getComponent(ref, sectionType)?.get(key.pos) ?: return null
        return Found(key, block).takeIf { block.id == id }
    }

    /**
     * True if the section holding [location] is still loading its surveillance blocks.
     */
    fun isLoading(location: ReinforcementStore.Location): Boolean =
        location.grid.store.getComponent(location.sectionRef, sectionType)?.isLoading ?: true

    fun group(block: SurveillanceBlock): Group? = groupsService.getGroup(block.group)

    fun state(block: SurveillanceBlock, now: Long = System.currentTimeMillis()): State =
        SurveillanceRules.state(block, group(block), now, config)

    // Reinforcement decides ownership: a block is active exactly while reinforced, and belongs to that group.

    override fun onReinforced(
        location: ReinforcementStore.Location,
        reinforcement: BlockReinforcement,
        previous: BlockReinforcement?,
    ) {
        val kind = SurveillanceKind.ofBlock(reinforcement.blockId) ?: return
        val section = location.grid.store.getComponent(location.sectionRef, sectionType) ?: return
        val key = location.key
        val existing = section[key.pos]
        if (existing != null && existing.group == reinforcement.group && existing.kind == kind) return

        val now = System.currentTimeMillis()
        val block = SurveillanceBlock(
            id = UUID.randomUUID(),
            kind = kind,
            group = reinforcement.group,
            name = SurveillanceRules.defaultName(kind, key.pos),
            lastMemberVisit = now,
            createdAt = now,
        )
        section.put(key.pos, block)
        save(key, block)
    }

    override fun onRemoved(location: ReinforcementStore.Location, removed: BlockReinforcement) {
        SurveillanceKind.ofBlock(removed.blockId) ?: return
        val section = location.grid.store.getComponent(location.sectionRef, sectionType) ?: return
        remove(section, location.key)
    }

    private fun remove(section: SurveillanceSection, key: BlockKey) {
        // Removed while loading too, so what the loader brings can't bring it back
        section.remove(key.pos)
        // Its log goes with it
        blockWrites.enqueue(key, SurveillanceChange.Delete)
    }

    /**
     * Save [block]'s current settings.
     */
    fun save(key: BlockKey, block: SurveillanceBlock) {
        blockWrites.enqueue(key, SurveillanceChange.Upsert(block.copy()))
    }

    /**
     * A member of [found]'s group is in range at [now]: keep it awake.
     */
    fun noteMemberVisit(found: Found, now: Long) {
        val block = found.block
        block.lastMemberVisit = now
        if (SurveillanceRules.shouldSaveVisit(block, now, config.visitPersistMinutes)) {
            block.lastSavedVisit = now
            save(found.key, block)
        }
    }

    /**
     * Log what [player] did at [x], [y], [z], if [found] is a Sentinel that logs right now and watches them.
     */
    @Suppress("LongParameterList")
    fun record(found: Found, action: LogAction, player: PlayerRef, x: Int, y: Int, z: Int, detail: String? = null) {
        val block = found.block
        val group = group(block) ?: return
        if (!SurveillanceRules.watches(group, player.uuid)) return
        if (!SurveillanceRules.logs(block.kind, state(block))) return
        val entry = LogEntry(
            id = UUID.randomUUID(),
            block = block.id,
            at = System.currentTimeMillis(),
            player = player.uuid,
            username = player.username,
            action = action,
            x = x,
            y = y,
            z = z,
            detail = detail,
        )
        logWrites.enqueue(entry.id, entry)
    }

    /**
     * Log [action] at [x], [y], [z] on every Sentinel in range that watches [player].
     */
    @Suppress("LongParameterList")
    fun recordAround(world: World, action: LogAction, player: PlayerRef, x: Int, y: Int, z: Int, detail: String?) {
        inRange(world, x, y, z).forEach { record(it, action, player, x, y, z, detail) }
    }

    /**
     * Tell the group that [intruder] walked into [found]'s range, unless the block is asleep, ignores them, or told
     * them about this player too recently.
     */
    fun alert(found: Found, intruder: PlayerRef, now: Long) {
        val block = found.block
        val group = group(block) ?: return
        if (!SurveillanceRules.watches(group, intruder.uuid)) return
        if (!SurveillanceRules.alerts(state(block, now))) return

        val cooldownKey = AlertKey(intruder.uuid, block.id)
        if (!SurveillanceRules.cooldownAllows(lastAlerts[cooldownKey], now, config.alertCooldownSeconds)) return
        lastAlerts[cooldownKey] = now

        val pos = found.pos
        val message = surveillanceTranslation("alert.enter")
            .param("group", group.path)
            .param("player", intruder.username)
            .param("name", block.name)
            .param("x", pos.x)
            .param("y", pos.y)
            .param("z", pos.z)
        // Everyone who belongs to the group, through a parent too, but not those only on its subgroups
        group.members
            .filter { it != intruder.uuid && SurveillanceRules.hearsAlerts(group, it, mutes) }
            .forEach { member -> Universe.get().getPlayer(member)?.sendMessage(message) }
    }

    fun isMuted(player: UUID, group: UUID): Boolean = Mute(player, group) in mutes

    fun setMuted(player: UUID, group: UUID, muted: Boolean) {
        val mute = Mute(player, group)
        val changed = if (muted) mutes.add(mute) else mutes.remove(mute)
        if (changed) muteWrites.enqueue(mute, muted)
    }

    /**
     * Forget a player who has left.
     */
    fun forget(player: UUID) {
        lastAlerts.keys.removeIf { it.player == player }
    }

    /**
     * Read [block]'s log, newest first, and hand it to [onLoaded] on [world]'s thread: null if it couldn't be read.
     */
    @Suppress("TooGenericExceptionCaught")
    fun loadLog(world: World, block: UUID, onLoaded: (List<LogEntry>?) -> Unit) {
        val limit = config.maxLogEntries
        executor.execute {
            val log = try {
                // Taken before the query, so an entry missing from it was saved before the query ran
                val pending = logWrites.snapshot().values.filter { it.block == block }
                (repository.loadLog(block, limit) + pending)
                    .distinctBy { it.id }
                    .sortedByDescending { it.at }
                    .take(limit)
            } catch (e: Exception) {
                SurveillanceModule.LOGGER.atSevere().withCause(e).log("Loading the log of $block failed")
                null
            }
            world.execute { onLoaded(log) }
        }
    }

    /**
     * Find every block of [groups], loaded or not, and hand them to [onLoaded] off the world thread: null if they
     * couldn't be read.
     */
    @Suppress("TooGenericExceptionCaught")
    fun listBlocks(groups: Collection<UUID>, onLoaded: (List<ListedBlock>?) -> Unit) {
        executor.execute {
            val blocks = try {
                // Taken before the query, so a change missing from it was saved before the query ran
                val pending = blockWrites.snapshot()
                withPending(repository.listForGroups(groups), pending, groups.toSet())
            } catch (e: Exception) {
                SurveillanceModule.LOGGER.atSevere().withCause(e).log("Listing surveillance blocks failed")
                null
            }
            onLoaded(blocks)
        }
    }

    companion object {
        /**
         * [rows] from the database with the changes not saved yet applied over them, sorted by name like the rows.
         */
        fun withPending(
            rows: List<ListedBlock>,
            pending: Map<BlockKey, SurveillanceChange>,
            groups: Set<UUID>,
        ): List<ListedBlock> {
            val byKey = rows.associateByTo(LinkedHashMap()) { BlockKey(it.world, it.pos.x, it.pos.y, it.pos.z) }
            pending.forEach { (key, change) ->
                val block = (change as? SurveillanceChange.Upsert)?.block
                if (block != null && block.group in groups) {
                    byKey[key] = ListedBlock(key.world, key.pos, block)
                } else {
                    byKey.remove(key)
                }
            }
            return byKey.values.sortedWith(compareBy({ it.block.name }, { it.block.id }))
        }
    }
}
