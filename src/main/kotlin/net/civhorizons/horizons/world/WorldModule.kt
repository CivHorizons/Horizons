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
import com.hypixel.hytale.server.core.universe.world.events.StartWorldEvent
import com.hypixel.hytale.server.core.universe.world.spawn.ISpawnProvider
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.util.replace
import net.civhorizons.horizons.world.command.PregenerateCommand
import net.civhorizons.horizons.world.event.RandomSpawnListener
import net.civhorizons.horizons.world.event.UncraftableItemsListener
import net.civhorizons.horizons.world.interaction.BlockChangeEvent
import net.civhorizons.horizons.world.interaction.GuardedCaptureCrateInteraction
import net.civhorizons.horizons.world.interaction.GuardedCarryInteraction
import net.civhorizons.horizons.world.interaction.GuardedChangeBlockInteraction
import net.civhorizons.horizons.world.interaction.GuardedChangeStateInteraction
import net.civhorizons.horizons.world.interaction.GuardedCycleBlockInteraction
import net.civhorizons.horizons.world.interaction.GuardedFarmingStageInteraction
import net.civhorizons.horizons.world.interaction.GuardedHarvestInteraction
import net.civhorizons.horizons.world.interaction.GuardedPourInteraction
import net.civhorizons.horizons.world.interaction.GuardedScoopInteraction
import net.civhorizons.horizons.world.metrics.PregenerationMetrics
import net.civhorizons.horizons.world.pregeneration.PregenerationService
import net.civhorizons.horizons.world.pregeneration.PregenerationSystem
import net.civhorizons.horizons.world.shape.BlockShaper
import net.civhorizons.horizons.world.shape.ShapeBreakSystem
import net.civhorizons.horizons.world.shape.ShapePlaceSystem
import net.civhorizons.horizons.world.spawn.RandomSpawnProvider
import net.civhorizons.horizons.world.system.WorldBorderSystem
import net.civhorizons.horizons.world.system.WorldBorderVisualSystem

class WorldModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: WorldConfig by configFile("Config/World", WorldConfig.CODEC)

    // Blocks that change shape with their neighbours. Other modules register theirs, before or after setup.
    val shapes = BlockShaper()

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
            it.worldConfigProvider = DefaultWorldGenProvider(it.worldConfigProvider, config.worldGen)
        }

        // Set before the world starts, so events saved in it are stopped as it loads
        horizons.eventRegistry.registerGlobal(AddWorldEvent::class.java) {
            WorldEventsWorldConfig.getOrCreate(it.world.worldConfig).isEnableWorldEvents = config.worldEventsEnabled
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

        replaceInteractions()
        setupPregeneration()
    }

    /**
     * Take over the game's interactions that change blocks without an event, so they fire a [BlockChangeEvent].
     */
    private fun replaceInteractions() {
        horizons.getCodecRegistry(Interaction.CODEC).run {
            replace("ChangeBlock", ChangeBlockInteraction.CODEC, ::GuardedChangeBlockInteraction)
            replace("ChangeState", ChangeStateInteraction.CODEC, ::GuardedChangeStateInteraction)
            replace("CycleBlockGroup", CycleBlockGroupInteraction.CODEC, ::GuardedCycleBlockInteraction)
            replace("CarryBlock", CarryBlockInteraction.CODEC, ::GuardedCarryInteraction)
            replace("PlaceFluid", PlaceFluidInteraction.CODEC, ::GuardedPourInteraction)
            replace("RefillContainer", RefillContainerInteraction.CODEC, ::GuardedScoopInteraction)
            replace("HarvestCrop", HarvestCropInteraction.CODEC, ::GuardedHarvestInteraction)
            replace("ChangeFarmingStage", ChangeFarmingStageInteraction.CODEC, ::GuardedFarmingStageInteraction)
            replace("UseCaptureCrate", UseCaptureCrateInteraction.CODEC, ::GuardedCaptureCrateInteraction)
        }
    }

    private fun setupPregeneration() {
        val pregeneration = PregenerationService(config)
        PregenerationMetrics(horizons.metricsModule.api, pregeneration)
        horizons.chunkStoreRegistry.registerSystem(PregenerationSystem(pregeneration))
        horizons.commandRegistry.registerCommand(PregenerateCommand(pregeneration, config))
        horizons.eventRegistry.registerGlobal(StartWorldEvent::class.java) {
            if (it.world === Universe.get().defaultWorld) pregeneration.resumeSaved(it.world)
        }
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("WorldModule")
    }
}
