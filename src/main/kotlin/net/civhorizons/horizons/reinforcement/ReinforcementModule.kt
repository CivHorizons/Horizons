package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.builtin.crafting.component.BenchBlock
import com.hypixel.hytale.codec.lookup.Priority
import com.hypixel.hytale.server.core.asset.type.blocktype.config.farming.FarmingStageData
import com.hypixel.hytale.server.core.asset.type.fluid.FluidTicker
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction
import com.hypixel.hytale.server.core.universe.world.connectedblocks.ConnectedBlockRuleSet
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.menu.MenuTab
import net.civhorizons.horizons.reinforcement.bench.ReinforcementBenchGate
import net.civhorizons.horizons.reinforcement.command.ReinforceCommand
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.component.CrackedSections
import net.civhorizons.horizons.reinforcement.connected.ReinforcementRoofRuleSet
import net.civhorizons.horizons.reinforcement.connected.ReinforcementTemplateRuleSet
import net.civhorizons.horizons.reinforcement.farming.ReinforcementBlockStage
import net.civhorizons.horizons.reinforcement.farming.ReinforcementStateStage
import net.civhorizons.horizons.reinforcement.farming.ReinforcementTreeStage
import net.civhorizons.horizons.reinforcement.fluid.ReinforcementFireTicker
import net.civhorizons.horizons.reinforcement.fluid.ReinforcementFluidTicker
import net.civhorizons.horizons.reinforcement.interaction.ReinforcementCaptureCrateInteraction
import net.civhorizons.horizons.reinforcement.interaction.ReinforcementCarryInteraction
import net.civhorizons.horizons.reinforcement.interaction.ReinforcementChangeBlockInteraction
import net.civhorizons.horizons.reinforcement.interaction.ReinforcementChangeStateInteraction
import net.civhorizons.horizons.reinforcement.interaction.ReinforcementCycleBlockInteraction
import net.civhorizons.horizons.reinforcement.interaction.ReinforcementDoorInteraction
import net.civhorizons.horizons.reinforcement.interaction.ReinforcementFarmingStageInteraction
import net.civhorizons.horizons.reinforcement.interaction.ReinforcementHarvestInteraction
import net.civhorizons.horizons.reinforcement.interaction.ReinforcementProcessingBenchInteraction
import net.civhorizons.horizons.reinforcement.system.EnsureReinforcementSectionSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementBreakSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementCrackSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementDamageSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementExplosionSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementInfoSparkleSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementPlaceSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementSectionLoadSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementSupportSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementUseSystem
import net.civhorizons.horizons.reinforcement.ui.ReinforcementPage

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

        service = ReinforcementService(
            ReinforcementStore(sectionType, crackedType, writes),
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
        val infoSparkles = ReinforcementInfoSparkleSystem(service, sectionType)
        horizons.entityStoreRegistry.registerSystem(infoSparkles)

        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) {
            service.players.forget(it.playerRef.uuid)
            infoSparkles.forget(it.playerRef.uuid)
        }

        replaceInteractions()
        replaceFluidTickers()
        replaceConnectedBlocks()
        replaceFarmingStages()
        BenchBlock.setOpenGate(ReinforcementBenchGate(service))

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
     * Take over the game's interactions that get past reinforcement without an event. Registered under the same names,
     * so every item and block already using one gets ours.
     */
    private fun replaceInteractions() {
        horizons.getCodecRegistry(Interaction.CODEC)
            .register(
                ReinforcementDoorInteraction.ID,
                ReinforcementDoorInteraction::class.java,
                ReinforcementDoorInteraction.codec(service),
            )
            .register(
                ReinforcementCycleBlockInteraction.ID,
                ReinforcementCycleBlockInteraction::class.java,
                ReinforcementCycleBlockInteraction.codec(service),
            )
            .register(
                ReinforcementChangeBlockInteraction.ID,
                ReinforcementChangeBlockInteraction::class.java,
                ReinforcementChangeBlockInteraction.codec(service),
            )
            .register(
                ReinforcementChangeStateInteraction.ID,
                ReinforcementChangeStateInteraction::class.java,
                ReinforcementChangeStateInteraction.codec(service),
            )
            .register(
                ReinforcementHarvestInteraction.ID,
                ReinforcementHarvestInteraction::class.java,
                ReinforcementHarvestInteraction.codec(service),
            )
            .register(
                ReinforcementProcessingBenchInteraction.ID,
                ReinforcementProcessingBenchInteraction::class.java,
                ReinforcementProcessingBenchInteraction.codec(service),
            )
            .register(
                ReinforcementCarryInteraction.ID,
                ReinforcementCarryInteraction::class.java,
                ReinforcementCarryInteraction.codec(service),
            )
            .register(
                ReinforcementFarmingStageInteraction.ID,
                ReinforcementFarmingStageInteraction::class.java,
                ReinforcementFarmingStageInteraction.codec(service),
            )
            .register(
                ReinforcementCaptureCrateInteraction.ID,
                ReinforcementCaptureCrateInteraction::class.java,
                ReinforcementCaptureCrateInteraction.codec(service),
            )
    }

    /**
     * The same for the fluids that wash blocks away, and fire, which is one too.
     */
    private fun replaceFluidTickers() {
        // Water and most other fluids name no ticker, and get the one with the lowest priority
        horizons.getCodecRegistry(FluidTicker.CODEC)
            .register(
                Priority.DEFAULT.before(),
                ReinforcementFluidTicker.ID,
                ReinforcementFluidTicker::class.java,
                ReinforcementFluidTicker.codec(service),
            )
            .register(
                ReinforcementFireTicker.ID,
                ReinforcementFireTicker::class.java,
                ReinforcementFireTicker.codec(service.store),
            )
    }

    /**
     * The same for the rules that join blocks up with the ones beside them.
     */
    private fun replaceConnectedBlocks() {
        horizons.getCodecRegistry(ConnectedBlockRuleSet.CODEC)
            .register(
                ReinforcementTemplateRuleSet.ID,
                ReinforcementTemplateRuleSet::class.java,
                ReinforcementTemplateRuleSet.codec(service),
            )
            .register(
                ReinforcementRoofRuleSet.ID,
                ReinforcementRoofRuleSet::class.java,
                ReinforcementRoofRuleSet.codec(service),
            )
    }

    /**
     * The same for the stages crops and trees grow through.
     */
    private fun replaceFarmingStages() {
        horizons.getCodecRegistry(FarmingStageData.CODEC)
            .register(
                ReinforcementBlockStage.ID,
                ReinforcementBlockStage::class.java,
                ReinforcementBlockStage.codec(service.store),
            )
            .register(
                ReinforcementStateStage.ID,
                ReinforcementStateStage::class.java,
                ReinforcementStateStage.codec(service.store),
            )
            .register(
                ReinforcementTreeStage.ID,
                ReinforcementTreeStage::class.java,
                ReinforcementTreeStage.codec(service.store),
            )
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
