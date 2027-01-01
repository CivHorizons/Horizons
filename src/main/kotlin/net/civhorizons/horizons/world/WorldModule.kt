package net.civhorizons.horizons.world

import com.hypixel.hytale.assetstore.event.LoadedAssetsEvent
import com.hypixel.hytale.assetstore.map.DefaultAssetMap
import com.hypixel.hytale.builtin.adventure.farming.interactions.ChangeFarmingStageInteraction
import com.hypixel.hytale.builtin.adventure.farming.interactions.HarvestCropInteraction
import com.hypixel.hytale.builtin.adventure.farming.interactions.UseCaptureCrateInteraction
import com.hypixel.hytale.builtin.adventure.worldevents.WorldEventsWorldConfig
import com.hypixel.hytale.event.EventPriority
import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe
import com.hypixel.hytale.server.core.event.events.PrepareUniverseEvent
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.ChangeBlockInteraction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.ChangeStateInteraction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.CycleBlockGroupInteraction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.PlaceFluidInteraction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.CarryBlockInteraction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.RefillContainerInteraction
import com.hypixel.hytale.server.core.universe.Universe
import com.hypixel.hytale.server.core.universe.world.events.AddWorldEvent
import com.hypixel.hytale.server.core.universe.world.events.AllWorldsLoadedEvent
import com.hypixel.hytale.server.core.universe.world.events.RemoveWorldEvent
import com.hypixel.hytale.server.core.universe.world.events.StartWorldEvent
import com.hypixel.hytale.server.core.universe.world.spawn.ISpawnProvider
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.util.replace
import net.civhorizons.horizons.world.command.PregenerateCommand
import net.civhorizons.horizons.world.deletion.SavedWorlds
import net.civhorizons.horizons.world.deletion.WorldConfigWatcher
import net.civhorizons.horizons.world.deletion.WorldDeletions
import net.civhorizons.horizons.world.event.BlockChangeEvent
import net.civhorizons.horizons.world.listener.RandomSpawnListener
import net.civhorizons.horizons.world.listener.UncraftableItemsListener
import net.civhorizons.horizons.world.metrics.PregenerationMetrics
import net.civhorizons.horizons.world.pregeneration.PregenerationService
import net.civhorizons.horizons.world.pregeneration.PregenerationSystem
import net.civhorizons.horizons.world.replacements.HorizonsCarryBlockInteraction
import net.civhorizons.horizons.world.replacements.HorizonsChangeBlockInteraction
import net.civhorizons.horizons.world.replacements.HorizonsChangeFarmingStageInteraction
import net.civhorizons.horizons.world.replacements.HorizonsChangeStateInteraction
import net.civhorizons.horizons.world.replacements.HorizonsCycleBlockGroupInteraction
import net.civhorizons.horizons.world.replacements.HorizonsHarvestCropInteraction
import net.civhorizons.horizons.world.replacements.HorizonsPlaceFluidInteraction
import net.civhorizons.horizons.world.replacements.HorizonsRefillContainerInteraction
import net.civhorizons.horizons.world.replacements.HorizonsUseCaptureCrateInteraction
import net.civhorizons.horizons.world.shape.BlockShaper
import net.civhorizons.horizons.world.shape.ShapeBreakSystem
import net.civhorizons.horizons.world.shape.ShapePlaceSystem
import net.civhorizons.horizons.world.spawn.RandomSpawnProvider
import net.civhorizons.horizons.world.system.WorldBorderSystem
import net.civhorizons.horizons.world.system.WorldBorderVisualSystem
import net.civhorizons.horizons.world.worldgen.DefaultWorldGenProvider

class WorldModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: WorldConfig by configFile("Config/World", WorldConfig.CODEC)

    // Blocks that change shape with their neighbours. Other modules register theirs, before or after setup.
    val shapes = BlockShaper()

    // Worlds that are permanently deleted. Other modules register to hear of them, before or after setup.
    val deletions = WorldDeletions(
        isLoaded = { Universe.get().getWorld(it) != null },
        isSaved = SavedWorlds { Universe.get().worldsPath }::contains,
        logInfo = { LOGGER.atInfo().log(it) },
        logWarning = { LOGGER.atWarning().log(it) },
        logSevere = { message, cause -> LOGGER.atSevere().withCause(cause).log(message) },
    )

    override fun setup() {
        val systemMetrics = horizons.metricsModule.systemMetrics
        horizons.entityStoreRegistry.registerSystem(ShapePlaceSystem(shapes, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(ShapeBreakSystem(shapes, systemMetrics))

        val borderSystem = WorldBorderSystem(config)
        horizons.entityStoreRegistry.registerSystem(borderSystem)

        val borderVisualSystem = WorldBorderVisualSystem(config)
        horizons.entityStoreRegistry.registerSystem(borderVisualSystem)

        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) {
            borderSystem.forget(it.playerRef.uuid)
            borderVisualSystem.forget(it.playerRef.uuid)
        }

        // Before any world loads, so the default world is created with our generator
        horizons.eventRegistry.registerGlobal(PrepareUniverseEvent::class.java) {
            val worldGen = DefaultWorldGenProvider(it.worldConfigProvider, config.worldGen)
            it.worldConfigProvider = WorldConfigWatcher(worldGen, deletions)
        }

        // Set before the world starts, so events saved in it are stopped as it loads
        horizons.eventRegistry.registerGlobal(AddWorldEvent::class.java) {
            WorldEventsWorldConfig.getOrCreate(it.world.worldConfig).isEnableWorldEvents = config.worldEventsEnabled
        }

        // Worlds save their own PvP setting, off by default, so ours is set on new and existing ones alike
        horizons.eventRegistry.registerGlobal(AddWorldEvent::class.java) {
            it.world.worldConfig.isPvpEnabled = config.pvpEnabled
            it.world.worldConfig.markChanged()
        }

        // Last, so Hytale's crafting plugin has added the recipes to its benches before they are removed
        val uncraftable = UncraftableItemsListener(config.uncraftableItems)
        horizons.eventRegistry.register(
            EventPriority.LAST,
            LoadedAssetsEvent::class.java,
            CraftingRecipe::class.java,
        ) { event: LoadedAssetsEvent<String, CraftingRecipe, DefaultAssetMap<String, CraftingRecipe>> ->
            uncraftable.onRecipesLoaded(event)
        }

        horizons.getCodecRegistry(ISpawnProvider.CODEC)
            .register(RandomSpawnProvider.ID, RandomSpawnProvider::class.java, RandomSpawnProvider.CODEC)
        val randomSpawn = RandomSpawnListener(config)
        horizons.eventRegistry.registerGlobal(StartWorldEvent::class.java) { randomSpawn.onWorldStart(it) }

        watchDeletions()
        replaceInteractions()
        setupPregeneration()
    }

    private fun watchDeletions() {
        horizons.eventRegistry.registerGlobal(AllWorldsLoadedEvent::class.java) { deletions.allWorldsLoaded() }
        horizons.eventRegistry.registerGlobal(RemoveWorldEvent::class.java) {
            val world = it.world
            // Asking to remove a world that is already being removed joins that removal, without another event
            deletions.removing(world.worldConfig.uuid, world.savePath, world.worldConfig.isDeleteOnRemove) {
                Universe.get().removeWorldAsync(world.name)
            }
        }
    }

    /**
     * Take over the game's interactions that change blocks without an event, so they fire a [BlockChangeEvent].
     */
    private fun replaceInteractions() {
        horizons.getCodecRegistry(Interaction.CODEC).run {
            replace("ChangeBlock", ChangeBlockInteraction.CODEC, ::HorizonsChangeBlockInteraction)
            replace("ChangeState", ChangeStateInteraction.CODEC, ::HorizonsChangeStateInteraction)
            replace("CycleBlockGroup", CycleBlockGroupInteraction.CODEC, ::HorizonsCycleBlockGroupInteraction)
            replace("CarryBlock", CarryBlockInteraction.CODEC, ::HorizonsCarryBlockInteraction)
            replace("PlaceFluid", PlaceFluidInteraction.CODEC, ::HorizonsPlaceFluidInteraction)
            replace("RefillContainer", RefillContainerInteraction.CODEC, ::HorizonsRefillContainerInteraction)
            replace("HarvestCrop", HarvestCropInteraction.CODEC, ::HorizonsHarvestCropInteraction)
            replace("ChangeFarmingStage", ChangeFarmingStageInteraction.CODEC, ::HorizonsChangeFarmingStageInteraction)
            replace("UseCaptureCrate", UseCaptureCrateInteraction.CODEC, ::HorizonsUseCaptureCrateInteraction)
        }
    }

    private fun setupPregeneration() {
        val pregeneration = PregenerationService(config)
        PregenerationMetrics(horizons.metricsModule.service, pregeneration)
        horizons.chunkStoreRegistry.registerSystem(PregenerationSystem(pregeneration))
        horizons.commandRegistry.registerCommand(PregenerateCommand(pregeneration, config))
        horizons.eventRegistry.registerGlobal(StartWorldEvent::class.java) {
            if (it.world === Universe.get().defaultWorld) pregeneration.resumeSaved(it.world)
        }
    }

    /**
     * The modules that hear of deleted worlds, and the database, shut down after this one.
     */
    override fun shutdown() = deletions.finishChecks(DELETION_TIMEOUT_MILLIS)

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("WorldModule")

        private const val DELETION_TIMEOUT_MILLIS = 5_000L
    }
}
