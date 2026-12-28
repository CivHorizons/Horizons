package net.civhorizons.horizons.aegis

import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.aegis.interaction.AegisPourInteraction
import net.civhorizons.horizons.aegis.interaction.AegisScoopInteraction
import net.civhorizons.horizons.aegis.system.AegisPlaceSystem
import net.civhorizons.horizons.aegis.system.AegisUseSystem
import net.civhorizons.horizons.aegis.ui.AegisTabPage
import net.civhorizons.horizons.menu.MenuTab
import net.civhorizons.horizons.menu.command.OpenMenuCommand

/**
 * Aegis: reinforced blocks whose fields stop non-members building or claiming around them.
 */
class AegisModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: AegisConfig by configFile("Config/Aegis", AegisConfig.CODEC)

    lateinit var service: AegisService
        private set

    override fun setup() {
        // An Aegis references its group, so this registers after groups
        val database = horizons.databaseModule
        val writes = database.writer.register(AegisWriteDomain)

        val reinforcement = horizons.reinforcementModule.service
        service = AegisService(AegisIndex(), writes, horizons.groupsModule.api, reinforcement.store, config)

        // Fields reach well past their own chunk, so every Aegis is loaded now. A failure stops the server rather
        // than leave fields down.
        val loaded = AegisRepository(database.dataSource).loadAll()
        service.load(loaded)
        LOGGER.atInfo().log("Loaded %d Aegis", loaded.size)

        reinforcement.store.addListener(service)
        reinforcement.store.addGuard(service)
        reinforcement.addGrowthGuard(service)
        reinforcement.addFlowGuard(service)

        val systemMetrics = horizons.metricsModule.systemMetrics
        horizons.entityStoreRegistry.registerSystem(AegisPlaceSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(AegisUseSystem(service, systemMetrics))

        // Buckets move fluids without an event, so these take over the game's own interactions
        horizons.getCodecRegistry(Interaction.CODEC)
            .register(
                AegisPourInteraction.ID,
                AegisPourInteraction::class.java,
                AegisPourInteraction.codec(service, reinforcement),
            )
            .register(AegisScoopInteraction.ID, AegisScoopInteraction::class.java, AegisScoopInteraction.codec(service))

        val menu = horizons.menuModule
        menu.register(MenuTab(MENU_TAB, aegisTranslation("tab.title"), "Pages/Aegis/AegisTab.ui") { AegisTabPage(it) })
        horizons.commandRegistry.registerCommand(OpenMenuCommand(menu, MENU_TAB, "Manage your Aegis blocks"))

        // Aegis blocks sit flush against solid neighbours and show their crystals on open faces
        horizons.worldModule.shapes.register(*AegisKind.entries.map { it.blockId }.toTypedArray())
    }

    companion object {
        const val MENU_TAB = "aegis"

        val LOGGER = Horizons.LOGGER.getSubLogger("AegisModule")
    }
}
