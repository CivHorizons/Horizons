package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockStateFarmingStageData
import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockTypeFarmingStageData
import com.hypixel.hytale.builtin.adventure.farming.config.stages.PrefabFarmingStageData
import com.hypixel.hytale.builtin.crafting.component.BenchBlock
import com.hypixel.hytale.builtin.crafting.interaction.OpenProcessingBenchInteraction
import com.hypixel.hytale.codec.lookup.Priority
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
import net.civhorizons.horizons.menu.MenuTab
import net.civhorizons.horizons.reinforcement.bench.BenchUpgradeSystem
import net.civhorizons.horizons.reinforcement.bench.ReinforcementBenchGate
import net.civhorizons.horizons.reinforcement.bench.ReinforcementProcessingBenchInteraction
import net.civhorizons.horizons.reinforcement.command.ReinforceCommand
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.component.CrackedSections
import net.civhorizons.horizons.reinforcement.connected.ReinforcementRoofRuleSet
import net.civhorizons.horizons.reinforcement.connected.ReinforcementTemplateRuleSet
import net.civhorizons.horizons.reinforcement.door.ReinforcementDoorInteraction
import net.civhorizons.horizons.reinforcement.farming.ReinforcementBlockStage
import net.civhorizons.horizons.reinforcement.farming.ReinforcementStateStage
import net.civhorizons.horizons.reinforcement.farming.ReinforcementTreeStage
import net.civhorizons.horizons.reinforcement.fluid.ReinforcementFireTicker
import net.civhorizons.horizons.reinforcement.fluid.ReinforcementFluidTicker
import net.civhorizons.horizons.reinforcement.hook.ReinforcementHooks
import net.civhorizons.horizons.reinforcement.system.EnsureReinforcementSectionSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementBreakSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementChangeSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementCrackSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementDamageSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementExplosionSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementInfoSparkleSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementPlaceSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementSectionLoadSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementSupportSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementUseSystem
import net.civhorizons.horizons.reinforcement.ui.ReinforcementPage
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
            horizons.groupsModule.api,
            ReinforcementPlayerState(),
            config,
        )

        ReinforcementSupportSystem.removeVanilla(ChunkStore.REGISTRY)
        horizons.chunkStoreRegistry.registerSystem(ReinforcementSupportSystem(service.store))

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
            service.players.forget(it.playerRef.uuid)
            infoSparkles.forget(it.playerRef.uuid)
        }

        replaceVanilla()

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

    /**
     * Take over the parts of the game that get past reinforcement without an event.
     */
    private fun replaceVanilla() {
        horizons.getCodecRegistry(Interaction.CODEC).run {
            replace("Door", DoorInteraction.CODEC) { ReinforcementDoorInteraction(service) }
            replace("OpenProcessingBench", OpenProcessingBenchInteraction.CODEC) {
                ReinforcementProcessingBenchInteraction(service)
            }
        }
        BenchBlock.setOpenGate(ReinforcementBenchGate(service))

        // The fluids that wash blocks away, and fire, which is one too. Water and most others name no ticker.
        horizons.getCodecRegistry(FluidTicker.CODEC).run {
            replace("Default", DefaultFluidTicker.CODEC, Priority.DEFAULT.before()) {
                ReinforcementFluidTicker(service)
            }
            replace("Fire", FireFluidTicker.CODEC) { ReinforcementFireTicker(service.store) }
        }

        // The rules that join blocks up with the ones beside them
        horizons.getCodecRegistry(ConnectedBlockRuleSet.CODEC).run {
            replace("CustomTemplate", CustomTemplateConnectedBlockRuleSet.CODEC) {
                ReinforcementTemplateRuleSet(service)
            }
            replace("Roof", RoofConnectedBlockRuleSet.CODEC) { ReinforcementRoofRuleSet(service) }
        }

        // The stages crops and trees grow through
        horizons.getCodecRegistry(FarmingStageData.CODEC).run {
            replace("BlockType", BlockTypeFarmingStageData.CODEC) { ReinforcementBlockStage(service.store) }
            replace("BlockState", BlockStateFarmingStageData.CODEC) { ReinforcementStateStage(service.store) }
            replace("Prefab", PrefabFarmingStageData.CODEC) { ReinforcementTreeStage(service.store) }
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
