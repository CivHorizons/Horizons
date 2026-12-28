package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.protocol.SoundCategory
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
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.groups.GroupsAPI
import net.civhorizons.horizons.reinforcement.ReinforcementStore.Location
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.component.Protection
import net.civhorizons.horizons.reinforcement.connected.Builders
import net.civhorizons.horizons.reinforcement.connected.GrowthGuard
import net.civhorizons.horizons.reinforcement.fluid.FlowGuard
import net.civhorizons.horizons.util.WorldSound
import net.civhorizons.horizons.util.itemName
import org.joml.Vector3d
import org.joml.Vector3i
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.ceil

/**
 * Everything the reinforcement event systems share. Storage, groups, config, player modes, and the inventory and
 * feedback helpers. Call only on the world thread, from inside an EntityStore event handler.
 */
@Suppress("TooManyFunctions")
class ReinforcementService(
    val store: ReinforcementStore,
    val groupsApi: GroupsAPI,
    val players: ReinforcementPlayerState,
    val config: ReinforcementConfig,
) {

    val builders = Builders()

    private val growthGuards = CopyOnWriteArrayList<GrowthGuard>()
    private val flowGuards = CopyOnWriteArrayList<FlowGuard>()

    private val reinforceSound = WorldSound(REINFORCE_SOUND_ID)

    /**
     * Whether the block at [location] may be reinforced at all.
     */
    fun isReinforceable(location: Location): Boolean {
        val blockType = location.blockType ?: return false
        return !location.isEmpty && blockType.id !in config.nonReinforceableBlocks
    }

    /**
     * Why [player] may not open or use the block at [position], or null if its reinforcement doesn't stop them.
     */
    fun useRefusal(grid: ChunkGrid, position: Vector3i, player: UUID): Message? =
        refusal(grid, position, "use.locked") { ReinforcementRules.canAccess(it, player) }

    /**
     * Why [player] may not change the block at [position] in one go, or null if its reinforcement doesn't stop them.
     * Null for [player] is something that isn't a player, which no group lets through.
     */
    fun changeRefusal(grid: ChunkGrid, position: Vector3i, player: UUID?): Message? =
        refusal(grid, position, "break.reinforced") {
            player != null && ReinforcementRules.canBypass(it, player, players[player].bypass)
        }

    @Suppress("ReturnCount")
    private fun refusal(grid: ChunkGrid, position: Vector3i, reason: String, allowed: (Group?) -> Boolean): Message? {
        if (!grid.isMainChunkGrid) return null
        val location = store.locate(grid, position) ?: return null
        if (location.isLoading) return reinforcementTranslation("loading")
        val existing = store.get(location) ?: return null
        return if (allowed(groupsApi.getGroup(existing.group))) null else reinforcementTranslation(reason)
    }

    fun addGrowthGuard(guard: GrowthGuard) {
        growthGuards.add(guard)
    }

    /**
     * Whether [builder] may make the block at [position] grow into [gained], as far as other modules are concerned.
     * If not, they are told. Null for [builder] is a change no player is known to have caused.
     */
    fun mayGrowInto(grid: ChunkGrid, position: Vector3i, gained: Set<Vector3i>, builder: PlayerRef?): Boolean {
        val isReinforced = store.protectionAt(grid, position.x, position.y, position.z) != Protection.NONE
        val refusal = growthGuards.firstNotNullOfOrNull { it.refuseGrowth(grid, gained, builder?.uuid, isReinforced) }
        refusal?.let { builder?.sendMessage(it) }
        return refusal == null
    }

    fun addFlowGuard(guard: FlowGuard) {
        flowGuards.add(guard)
    }

    /**
     * Whether another module keeps a fluid at [from] out of [to] in [grid]. Safe on any thread, unlike the rest.
     */
    fun stopsFlow(grid: ChunkGrid, from: Vector3i, to: Vector3i): Boolean =
        flowGuards.any { it.stopsFlow(grid, from, to) }

    /**
     * The active groups [player] can reinforce to, sorted by path.
     */
    fun reinforceableGroups(player: UUID): List<Group> = groupsApi.getGroups().values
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
        return reinforcement
    }

    /**
     * A puff of stars in the material's color bursting out of a newly reinforced block, for the player who did it.
     */
    fun burst(playerRef: PlayerRef, location: Location, material: String) {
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
     * Give one [itemId] back, if the material refunds. Anything that doesn't fit is lost, and the player is told.
     */
    fun refund(
        commandBuffer: CommandBuffer<EntityStore>,
        chunk: ArchetypeChunk<EntityStore>,
        index: Int,
        itemId: String,
        playerRef: PlayerRef?,
    ) {
        if (config.material(itemId)?.refund != true) return
        val inventory = InventoryComponent.getCombined(
            commandBuffer, chunk, index, *InventoryComponent.HOTBAR_STORAGE_BACKPACK,
        )
        give(inventory, itemId, playerRef)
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
            playerRef?.sendMessage(reinforcementTranslation("refund.full").param("material", itemName(itemId)))
        }
    }

    /**
     * Describe a reinforcement for info mode.
     */
    fun describe(reinforcement: BlockReinforcement) = reinforcementTranslation("info.reinforced")
        .param("group", groupsApi.getGroup(reinforcement.group)?.path ?: "?")
        .param("material", itemName(reinforcement.material))
        .param("health", ceil(reinforcement.health).toInt())
        .param("max", ceil(reinforcement.maxHealth).toInt())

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

    private fun center(location: Location) =
        Vector3d(location.origin.x + HALF, location.origin.y + HALF, location.origin.z + HALF)

    private companion object {
        const val HALF = 0.5
        const val REINFORCE_SOUND_ID = "SFX_Metal_Build"
    }
}
