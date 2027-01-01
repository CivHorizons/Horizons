package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.event.IEventBus
import com.hypixel.hytale.protocol.BlockParticleEvent
import com.hypixel.hytale.protocol.SoundCategory
import com.hypixel.hytale.protocol.packets.interface_.NotificationStyle
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.inventory.container.ItemContainer
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.ParticleUtil
import com.hypixel.hytale.server.core.universe.world.SoundUtil
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.groups.GroupsService
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.connected.Builders
import net.civhorizons.horizons.reinforcement.data.RecentDamage
import net.civhorizons.horizons.reinforcement.data.RecentHits
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore.Location
import net.civhorizons.horizons.reinforcement.event.PlayerInspectReinforcementEvent
import net.civhorizons.horizons.reinforcement.event.PlayerReinforceBlockEvent
import net.civhorizons.horizons.reinforcement.event.PlayerTakeBackReinforcementEvent
import net.civhorizons.horizons.reinforcement.hook.ReinforcementHooks
import net.civhorizons.horizons.reinforcement.metrics.ReinforcementMetrics
import net.civhorizons.horizons.reinforcement.model.Protection
import net.civhorizons.horizons.reinforcement.model.ReinforcementRules
import net.civhorizons.horizons.reinforcement.ui.LockedRattle
import net.civhorizons.horizons.reinforcement.ui.ReinforcementEffects
import net.civhorizons.horizons.reinforcement.ui.reinforcementTranslation
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.WorldSound
import net.civhorizons.horizons.util.blocksAt
import net.civhorizons.horizons.util.fireEvent
import net.civhorizons.horizons.util.footprintAt
import net.civhorizons.horizons.util.itemName
import net.civhorizons.horizons.util.notify
import org.joml.Vector3d
import org.joml.Vector3i
import java.util.UUID
import kotlin.math.ceil

/**
 * Everything the reinforcement event systems share. Storage, groups, config, player modes, and the inventory and
 * feedback helpers. Call only on the world thread, from inside an EntityStore event handler.
 */
@Suppress("TooManyFunctions")
class ReinforcementService(
    val store: ReinforcementStore,
    val hooks: ReinforcementHooks,
    val groupsService: GroupsService,
    val players: ReinforcementPlayerState,
    val config: ReinforcementConfig,
    val metrics: ReinforcementMetrics,
    private val eventBus: IEventBus,
) {

    val builders = Builders()

    val hits = RecentHits()

    val recentDamage = RecentDamage(config.repairDelaySeconds)

    private val reinforceSound = WorldSound(REINFORCE_SOUND_ID)

    private val lockedSounds = listOf(WorldSound("SFX_Metal_Hit"), WorldSound("SFX_Wood_Hit"))
    private val rattleSounds = listOf(WorldSound("SFX_Horizons_Locked_Rattle"))

    /**
     * Whether the block at [location] may be reinforced at all.
     */
    fun isReinforceable(location: Location): Boolean {
        val blockType = location.blockType ?: return false
        return !location.isEmpty && blockType.id !in config.nonReinforceableBlocks
    }

    // For each of these, null for the player is something that isn't one, which no group lets through

    /**
     * Whether [player] breaks blocks reinforced to [group] as if they weren't reinforced.
     */
    fun canBypass(group: UUID, player: UUID?): Boolean =
        player != null && ReinforcementRules.canBypass(groupsService.getGroup(group), player, players[player].bypass)

    /**
     * Why [player] may not open or use the block at [position], or null if its reinforcement doesn't stop them.
     */
    fun useRefusal(grid: ChunkGrid, position: Vector3i, player: UUID?): Message? =
        locate(grid, position)?.let { location ->
            refusal(location, "use.locked") {
                player != null && ReinforcementRules.canAccess(groupsService.getGroup(it.group), player)
            }
        }

    /**
     * Why [player] may not change the block at [position] in one go, or null if its reinforcement doesn't stop them.
     */
    fun changeRefusal(grid: ChunkGrid, position: Vector3i, player: UUID?): Message? =
        locate(grid, position)?.let { changeRefusal(it, player) }

    /**
     * The same for the block at [location].
     */
    fun changeRefusal(location: Location, player: UUID?): Message? =
        refusal(location, "break.reinforced") { canBypass(it.group, player) }

    private fun locate(grid: ChunkGrid, position: Vector3i): Location? =
        if (grid.isMainChunkGrid) store.locate(grid, position) else null

    @Suppress("ReturnCount")
    private fun refusal(location: Location, reason: String, isAllowed: (BlockReinforcement) -> Boolean): Message? {
        if (location.isLoading) return reinforcementTranslation("loading")
        val existing = store.get(location) ?: return null
        return if (isAllowed(existing)) null else reinforcementTranslation(reason)
    }

    /**
     * Why [builder] may not make the block at [position] grow into [gained], or null if nothing stops them. Null for
     * [builder] is a change no player is known to have caused.
     */
    fun growthRefusal(grid: ChunkGrid, position: Vector3i, gained: Set<Vector3i>, builder: UUID?): Message? {
        val isReinforced = store.protectionAt(grid, position.x, position.y, position.z) != Protection.NONE
        val tooSoon = if (isReinforced) repairRefusal(grid, gained) else null
        return tooSoon ?: hooks.growthRefusal(grid, gained, builder, isReinforced)
    }

    /**
     * Why a block covering all of [footprint] can't be reinforced yet, or null if no reinforcement there was damaged
     * recently.
     */
    fun repairRefusal(grid: ChunkGrid, footprint: Set<Vector3i>): Message? {
        val world = grid.world.worldConfig.uuid
        if (footprint.none { BlockKey(world, it.x, it.y, it.z) in recentDamage }) return null
        return reinforcementTranslation("reinforce.recentlyhit")
            .param("seconds", ceil(config.repairDelaySeconds).toInt())
    }

    /**
     * Break [damage] off the [existing] reinforcement at [location]. The caller saves or removes it.
     *
     * @return true if it is broken through and should be removed
     */
    fun damage(location: Location, existing: BlockReinforcement, damage: Float): Boolean {
        val brokenThrough = ReinforcementRules.applyDamage(existing, damage)
        if (damage > 0f) {
            metrics.damaged(existing.material, brokenThrough)
            val key = location.key
            location.grid.footprintAt(location.origin).forEach {
                recentDamage.record(key.copy(x = it.x, y = it.y, z = it.z))
            }
        }
        return brokenThrough
    }

    /**
     * The active groups [player] can reinforce to, sorted by path.
     */
    fun reinforceableGroups(player: UUID): List<Group> = groupsService.getGroups().values
        .filter { ReinforcementRules.canReinforce(it, player) }
        .sortedBy { it.path.lowercase() }

    /**
     * Apply a new reinforcement with full strength.
     */
    fun reinforce(location: Location, group: UUID, material: String, strength: Float): BlockReinforcement {
        val reinforcement = BlockReinforcement(
            group = group,
            material = material,
            health = strength,
            maxHealth = strength,
            blockId = location.blockType?.id.orEmpty(),
            createdAt = System.currentTimeMillis(),
        )
        store.put(location, reinforcement)
        metrics.placed(material)
        return reinforcement
    }

    /**
     * Apply a new reinforcement with full strength, which [playerRef] made, in place of [replaced] if there was one.
     * They see it burst out of the block.
     */
    @Suppress("LongParameterList")
    fun reinforce(
        playerRef: PlayerRef,
        location: Location,
        group: UUID,
        material: String,
        strength: Float,
        replaced: BlockReinforcement? = null,
    ): BlockReinforcement {
        val reinforcement = reinforce(location, group, material, strength)
        burst(playerRef, location, material)
        eventBus.fireEvent(PlayerReinforceBlockEvent(playerRef, location, reinforcement, replaced))
        return reinforcement
    }

    /**
     * [playerRef] hit a block in info mode, which has [reinforcement] on it, or null if it has none.
     */
    fun inspect(playerRef: PlayerRef, location: Location, reinforcement: BlockReinforcement?) {
        hits.record(playerRef.uuid, location.grid.world.name, reinforcement)
        reinforcement?.let { eventBus.fireEvent(PlayerInspectReinforcementEvent(playerRef, it)) }
    }

    /**
     * Tell other modules that [playerRef] took [reinforcement] away by breaking its block.
     */
    fun takenBack(playerRef: PlayerRef, reinforcement: BlockReinforcement) =
        eventBus.fireEvent(PlayerTakeBackReinforcementEvent(playerRef, reinforcement))

    /**
     * A puff of stars in the material's color bursting out of a newly reinforced block, for the player who did it.
     */
    private fun burst(playerRef: PlayerRef, location: Location, material: String) {
        if (!config.effectsEnabled) return
        val origin = location.origin
        val color = ReinforcementEffects.colorOf(config.particleColor(material))
        ReinforcementEffects.burst(playerRef, origin.x, origin.y, origin.z, color)
    }

    /**
     * Take one [itemId] from the entity's hotbar, utility, or storage.
     *
     * @return false if they have none
     */
    fun consume(
        commandBuffer: CommandBuffer<EntityStore>,
        chunk: ArchetypeChunk<EntityStore>,
        index: Int,
        itemId: String,
    ): Boolean {
        val inventory = InventoryComponent.getCombined(
            commandBuffer, chunk, index, *InventoryComponent.HOTBAR_UTILITY_CONSUMABLE_STORAGE,
        )
        return inventory.removeItemStack(ItemStack(itemId, 1)).succeeded()
    }

    /**
     * How many of [itemId] the player carries, counting everywhere [consume] takes from.
     */
    fun carried(store: Store<EntityStore>, ref: Ref<EntityStore>, itemId: String): Int =
        InventoryComponent.getCombined(store, ref, *InventoryComponent.HOTBAR_UTILITY_CONSUMABLE_STORAGE)
            .countItemStacks { it.itemId == itemId }

    /**
     * Whether a player gets the material back when they take [reinforcement] away.
     */
    fun refunds(reinforcement: BlockReinforcement): Boolean =
        config.material(reinforcement.material)?.refund == true &&
            ReinforcementRules.isRefundable(reinforcement, config.maxRefundDamage)

    /**
     * Give the material of [reinforcement] back, if it [refunds]. Anything that doesn't fit is lost, and the player is
     * told.
     */
    fun refund(
        commandBuffer: CommandBuffer<EntityStore>,
        chunk: ArchetypeChunk<EntityStore>,
        index: Int,
        reinforcement: BlockReinforcement,
        playerRef: PlayerRef?,
    ) {
        if (!refunds(reinforcement)) return
        val inventory = InventoryComponent.getCombined(
            commandBuffer, chunk, index, *InventoryComponent.HOTBAR_STORAGE_BACKPACK,
        )
        give(inventory, reinforcement.material, playerRef)
    }

    /**
     * Give one [itemId] back that was taken for a reinforcement that never happened.
     */
    fun giveBack(ref: Ref<EntityStore>, itemId: String, playerRef: PlayerRef) {
        val inventory = InventoryComponent.getCombined(
            ref.store, ref, *InventoryComponent.HOTBAR_STORAGE_BACKPACK,
        )
        give(inventory, itemId, playerRef)
    }

    private fun give(inventory: ItemContainer, itemId: String, playerRef: PlayerRef?) {
        val remainder = inventory.addItemStack(ItemStack(itemId, 1)).remainder
        if (remainder != null && !remainder.isEmpty) {
            playerRef?.notify(
                reinforcementTranslation("refund.full").param("material", itemName(itemId)),
                NotificationStyle.Warning,
                // One for each material, so losing two shows both
                tag = "horizons-refund-full-$itemId",
            )
        }
    }

    /**
     * The game's own "you can't break this" particles and sound, at the block.
     */
    fun playBlocked(location: Location, commandBuffer: CommandBuffer<EntityStore>) {
        val world = commandBuffer.externalData.world
        val effects = world.gameplayConfig.gatheringConfig.unbreakableBlockConfig
        val center = center(location)
        effects.particleSystemId?.let { ParticleUtil.spawnParticleEffect(it, center, commandBuffer) }
        effects.soundEventIndex.takeIf { it != SoundEvent.EMPTY_ID }?.let {
            SoundUtil.playSoundEvent3d(location.grid, it, SoundCategory.SFX, center, commandBuffer)
        }
    }

    fun playReinforced(location: Location, commandBuffer: CommandBuffer<EntityStore>) {
        reinforceSound.index()?.let {
            SoundUtil.playSoundEvent3d(location.grid, it, SoundCategory.SFX, center(location), commandBuffer)
        }
    }

    /**
     * Shake and rattle the locked door or chest at [position], or knock on another block, for the player at [ref] only.
     */
    @Suppress("ReturnCount")
    fun playLocked(
        grid: ChunkGrid,
        position: Vector3i,
        ref: Ref<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
    ) {
        val playerRef = commandBuffer.getComponent(ref, PlayerRef.getComponentType()) ?: return
        val location = locate(grid, position) ?: return
        val blockType = location.blockType ?: return
        val blocks = grid.blocksAt(location.origin) ?: return
        val (x, y, z) = Triple(location.origin.x, location.origin.y, location.origin.z)

        val center = Vector3d()
        blockType.getBlockCenter(blocks.getRotationIndex(x, y, z), center)
        center.add(x.toDouble(), y.toDouble(), z.toDouble())
        val sounds = if (LockedRattle.rattles(blockType)) rattleSounds else lockedSounds
        sounds.forEach { sound ->
            sound.index()?.let {
                SoundUtil.playSoundEvent3dToPlayer(ref, it, SoundCategory.SFX, center, commandBuffer)
            }
        }
        grid.world.notificationHandler.sendBlockParticle(
            playerRef, center.x, center.y, center.z, blocks.get(x, y, z), BlockParticleEvent.Hit,
        )
        LockedRattle.shake(playerRef, location)
    }

    private fun center(location: Location) =
        Vector3d(location.origin.x + HALF, location.origin.y + HALF, location.origin.z + HALF)

    private companion object {
        const val HALF = 0.5
        const val REINFORCE_SOUND_ID = "SFX_Metal_Build"
    }
}
