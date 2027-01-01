package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.assetstore.event.LoadedAssetsEvent
import com.hypixel.hytale.assetstore.map.BlockTypeAssetMap
import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockStateFarmingStageData
import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockTypeFarmingStageData
import com.hypixel.hytale.builtin.adventure.farming.config.stages.PrefabFarmingStageData
import com.hypixel.hytale.builtin.crafting.component.BenchBlock
import com.hypixel.hytale.builtin.crafting.interaction.OpenProcessingBenchInteraction
import com.hypixel.hytale.codec.lookup.Priority
import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.farming.FarmingStageData
import com.hypixel.hytale.server.core.asset.type.fluid.DefaultFluidTicker
import com.hypixel.hytale.server.core.asset.type.fluid.FireFluidTicker
import com.hypixel.hytale.server.core.asset.type.fluid.FluidTicker
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.DoorInteraction
import com.hypixel.hytale.server.core.universe.world.connectedblocks.ConnectedBlockRuleSet
import com.hypixel.hytale.server.core.universe.world.connectedblocks.CustomTemplateConnectedBlockRuleSet
import com.hypixel.hytale.server.core.universe.world.connectedblocks.builtin.RoofConnectedBlockRuleSet
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.database.writer.DeletedWorldDomain
import net.civhorizons.horizons.groups.model.PermissionSection
import net.civhorizons.horizons.menu.ui.MenuTab
import net.civhorizons.horizons.reinforcement.bench.BenchUpgradeSystem
import net.civhorizons.horizons.reinforcement.bench.ReinforcementBenchGate
import net.civhorizons.horizons.reinforcement.command.ReinforceCommand
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.component.CrackedSections
import net.civhorizons.horizons.reinforcement.data.ReinforcementLoader
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState
import net.civhorizons.horizons.reinforcement.data.ReinforcementRepository
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore
import net.civhorizons.horizons.reinforcement.data.ReinforcementWriteDomain
import net.civhorizons.horizons.reinforcement.hook.ReinforcementHooks
import net.civhorizons.horizons.reinforcement.metrics.ReinforcementMetrics
import net.civhorizons.horizons.reinforcement.model.ReinforcementPermission
import net.civhorizons.horizons.reinforcement.replacements.HorizonsBlockPhysicsSystems
import net.civhorizons.horizons.reinforcement.replacements.HorizonsBlockStateFarmingStageData
import net.civhorizons.horizons.reinforcement.replacements.HorizonsBlockTypeFarmingStageData
import net.civhorizons.horizons.reinforcement.replacements.HorizonsCustomTemplateConnectedBlockRuleSet
import net.civhorizons.horizons.reinforcement.replacements.HorizonsDefaultFluidTicker
import net.civhorizons.horizons.reinforcement.replacements.HorizonsDoorInteraction
import net.civhorizons.horizons.reinforcement.replacements.HorizonsFireFluidTicker
import net.civhorizons.horizons.reinforcement.replacements.HorizonsOpenProcessingBenchInteraction
import net.civhorizons.horizons.reinforcement.replacements.HorizonsPrefabFarmingStageData
import net.civhorizons.horizons.reinforcement.replacements.HorizonsRoofConnectedBlockRuleSet
import net.civhorizons.horizons.reinforcement.system.EnsureReinforcementSectionSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementBreakSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementChangeSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementCrackSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementDamageSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementExplosionSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementInfoSparkleSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementPlaceSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementSectionLoadSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementUseSystem
import net.civhorizons.horizons.reinforcement.ui.LockedRattle
import net.civhorizons.horizons.reinforcement.ui.ReinforcementPage
import net.civhorizons.horizons.reinforcement.ui.reinforcementTranslation
import net.civhorizons.horizons.util.replace

class ReinforcementModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: ReinforcementConfig by configFile("Config/Reinforcement", ReinforcementConfig.CODEC)

    lateinit var service: ReinforcementService
        private set

    private lateinit var loader: ReinforcementLoader

    override fun setup() {
        // No codec: the live copy of a loaded section, never saved with the chunk. Postgres holds reinforcements.
        val sectionType = horizons.chunkStoreRegistry.registerComponent(
            BlockReinforcementSection::class.java,
            ::BlockReinforcementSection,
        )
        val crackedType = horizons.chunkStoreRegistry.registerResource(CrackedSections::class.java, ::CrackedSections)

        // Registered after groups on the writer, since reinforcements reference them
        val database = horizons.databaseModule
        val writes = database.writer.register(ReinforcementWriteDomain)
        val deletedWorlds = database.writer.register(DeletedWorldDomain("reinforcement"))
        horizons.worldModule.deletions.onDeleted { deletedWorlds.enqueue(it, Unit) }
        loader = ReinforcementLoader(
            ReinforcementRepository(database.dataSource),
            writes,
            database.loaderExecutor,
            sectionType,
            crackedType,
            LOGGER,
            database.sectionLoadMetrics,
        )
        horizons.chunkStoreRegistry.registerSystem(EnsureReinforcementSectionSystem(sectionType))
        horizons.chunkStoreRegistry.registerSystem(ReinforcementSectionLoadSystem(sectionType, loader))
        horizons.chunkStoreRegistry.registerSystem(ReinforcementCrackSystem(sectionType, crackedType))

        val hooks = ReinforcementHooks()
        service = ReinforcementService(
            ReinforcementStore(sectionType, crackedType, writes, hooks),
            hooks,
            horizons.groupsModule.service,
            ReinforcementPlayerState(),
            config,
            ReinforcementMetrics(horizons.metricsModule.service, config.materials.keys),
            HytaleServer.get().eventBus,
        )

        HorizonsBlockPhysicsSystems.removeVanilla(ChunkStore.REGISTRY)
        horizons.chunkStoreRegistry.registerSystem(HorizonsBlockPhysicsSystems.Ticking(service.store))

        registerEntitySystems(sectionType)

        addRattles()
        replaceVanilla()

        horizons.groupsModule.service.permissions.register(
            PermissionSection("reinforcement", ReinforcementPermission.entries, ::reinforcementTranslation),
        )

        val menu = horizons.menuModule
        menu.register(
            MenuTab(
                MENU_TAB,
                reinforcementTranslation("ui.title"),
                "Pages/Reinforcement/ReinforcementTab.ui",
            ) { ReinforcementPage(it) },
        )

        val commands = horizons.commandRegistry
        commands.registerCommand(ReinforceCommand(menu, service))
        ReinforceCommand.shortcuts(menu, service).forEach(commands::registerCommand)
    }

    private fun registerEntitySystems(sectionType: ComponentType<ChunkStore, BlockReinforcementSection>) {
        val systemMetrics = horizons.metricsModule.systemMetrics
        horizons.entityStoreRegistry.registerSystem(ReinforcementDamageSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(ReinforcementExplosionSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(ReinforcementBreakSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(ReinforcementPlaceSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(ReinforcementUseSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(ReinforcementChangeSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(BenchUpgradeSystem())
        val infoSparkles = ReinforcementInfoSparkleSystem(service, sectionType)
        horizons.entityStoreRegistry.registerSystem(infoSparkles)

        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) {
            infoSparkles.forget(it.playerRef.uuid)
        }
    }

    /**
     * Give doors and chests a shaking copy when the game's blocks load, and again for any that are edited.
     */
    private fun addRattles() {
        horizons.eventRegistry.register(
            LoadedAssetsEvent::class.java,
            BlockType::class.java,
        ) { event: LoadedAssetsEvent<String, BlockType, BlockTypeAssetMap<String, BlockType>> ->
            LockedRattle.addCopies(event.loadedAssets.values, event.query)
        }
    }

    /**
     * Take over the parts of the game that get past reinforcement without an event.
     */
    private fun replaceVanilla() {
        horizons.getCodecRegistry(Interaction.CODEC).run {
            replace("Door", DoorInteraction.CODEC) { HorizonsDoorInteraction(service) }
            replace("OpenProcessingBench", OpenProcessingBenchInteraction.CODEC) {
                HorizonsOpenProcessingBenchInteraction(service)
            }
        }
        BenchBlock.setOpenGate(ReinforcementBenchGate(service))

        // The fluids that wash blocks away, and fire, which is one too. Water and most others name no ticker.
        horizons.getCodecRegistry(FluidTicker.CODEC).run {
            replace("Default", DefaultFluidTicker.CODEC, Priority.DEFAULT.before()) {
                HorizonsDefaultFluidTicker(service)
            }
            replace("Fire", FireFluidTicker.CODEC) { HorizonsFireFluidTicker(service.store) }
        }

        // The rules that join blocks up with the ones beside them
        horizons.getCodecRegistry(ConnectedBlockRuleSet.CODEC).run {
            replace("CustomTemplate", CustomTemplateConnectedBlockRuleSet.CODEC) {
                HorizonsCustomTemplateConnectedBlockRuleSet(service)
            }
            replace("Roof", RoofConnectedBlockRuleSet.CODEC) { HorizonsRoofConnectedBlockRuleSet(service) }
        }

        // The stages crops and trees grow through
        horizons.getCodecRegistry(FarmingStageData.CODEC).run {
            replace("BlockType", BlockTypeFarmingStageData.CODEC) { HorizonsBlockTypeFarmingStageData(service.store) }
            replace("BlockState", BlockStateFarmingStageData.CODEC) {
                HorizonsBlockStateFarmingStageData(service.store)
            }
            replace("Prefab", PrefabFarmingStageData.CODEC) { HorizonsPrefabFarmingStageData(service.store) }
        }
    }

    override fun shutdown() {
        if (::service.isInitialized) service.store.close()
        if (::loader.isInitialized) loader.close()
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("ReinforcementModule")

        const val MENU_TAB = "reinforcement"
    }
}
