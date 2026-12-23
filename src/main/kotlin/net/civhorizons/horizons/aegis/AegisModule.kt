package net.civhorizons.horizons.aegis

import com.hypixel.hytale.server.core.util.Config
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.aegis.system.AegisPlaceSystem
import net.civhorizons.horizons.aegis.system.AegisUseSystem
import net.civhorizons.horizons.aegis.command.AegisCommand
import net.civhorizons.horizons.aegis.ui.AegisTabPage
import net.civhorizons.horizons.menu.MenuTab

/**
 * Aegis: reinforced blocks whose fields stop non-members building or claiming around them.
 */
class AegisModule(val horizons: Horizons, private val configHandle: Config<AegisConfig>) {

    val config: AegisConfig get() = configHandle.get()

    lateinit var service: AegisService
        private set

    fun setup() {
        LOGGER.atInfo().log("Aegis module starting...")

        configHandle.save()

        // An Aegis references its group, so this registers after groups
        val database = horizons.databaseModule
        val writes = database.writer.register(AegisWriteDomain)

        val reinforcement = horizons.reinforcementModule.service
        service = AegisService(AegisIndex(), writes, horizons.groupsModule.api, reinforcement.store) { config }

        // Fields reach well past their own chunk, so every Aegis is loaded now. A failure stops the server rather
        // than leave fields down.
        val loaded = AegisRepository(database.dataSource).loadAll()
        service.load(loaded)
        LOGGER.atInfo().log("Loaded %d Aegis", loaded.size)

        reinforcement.store.addListener(service)
        reinforcement.store.addGuard(service)

        val systemMetrics = horizons.metricsModule.systemMetrics
        horizons.entityStoreRegistry.registerSystem(AegisPlaceSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(AegisUseSystem(service, systemMetrics))

        val menu = horizons.menuModule
        menu.register(MenuTab(MENU_TAB, aegisTranslation("tab.title"), "Pages/Aegis/AegisTab.ui") { AegisTabPage(it) })
        horizons.commandRegistry.registerCommand(AegisCommand(menu))

        // Aegis blocks sit flush against solid neighbours and show their crystals on open faces
        horizons.worldModule.shapes.register(*AegisKind.entries.map { it.blockId }.toTypedArray())
    }

    companion object {
        const val MENU_TAB = "aegis"

        val LOGGER = Horizons.LOGGER.getSubLogger("AegisModule")
    }
}
