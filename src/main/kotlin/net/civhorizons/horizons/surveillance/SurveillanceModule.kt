package net.civhorizons.horizons.surveillance

import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.database.writer.DeletedWorldDomain
import net.civhorizons.horizons.groups.model.PermissionSection
import net.civhorizons.horizons.menu.command.OpenMenuCommand
import net.civhorizons.horizons.menu.ui.MenuTab
import net.civhorizons.horizons.surveillance.component.SurveillanceSection
import net.civhorizons.horizons.surveillance.data.SurveillanceBlockWriteDomain
import net.civhorizons.horizons.surveillance.data.SurveillanceLoader
import net.civhorizons.horizons.surveillance.data.SurveillanceLogWriteDomain
import net.civhorizons.horizons.surveillance.data.SurveillanceRepository
import net.civhorizons.horizons.surveillance.model.SurveillancePermission
import net.civhorizons.horizons.surveillance.system.EnsureSurveillanceSectionSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceBreakSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceContainerSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceDeathSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceEntrySystem
import net.civhorizons.horizons.surveillance.system.SurveillancePlaceSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceSectionLoadSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceUseSystem
import net.civhorizons.horizons.surveillance.task.SurveillanceCleanup
import net.civhorizons.horizons.surveillance.ui.SurveillanceTabPage
import net.civhorizons.horizons.surveillance.ui.surveillanceTranslation

/**
 * Sentries and Sentinels: reinforced blocks that alert their group when someone comes near, and for Sentinels, log
 * what they do.
 */
class SurveillanceModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: SurveillanceConfig by configFile("Config/Surveillance", SurveillanceConfig.CODEC)

    lateinit var service: SurveillanceService
        private set

    private lateinit var loader: SurveillanceLoader
    private lateinit var cleanup: SurveillanceCleanup

    override fun setup() {
        // No codec: the live copy of a loaded section, never saved with the chunk. Postgres holds the blocks.
        val sectionType = horizons.chunkStoreRegistry.registerComponent(
            SurveillanceSection::class.java,
            ::SurveillanceSection,
        )

        // Blocks reference groups, and log entries blocks, so they register after groups, in this order
        val database = horizons.databaseModule
        val blockWrites = database.writer.register(SurveillanceBlockWriteDomain)
        val logWrites = database.writer.register(SurveillanceLogWriteDomain)
        // Their log entries go with them
        val deletedWorlds = database.writer.register(DeletedWorldDomain("surveillance_block"))
        horizons.worldModule.deletions.onDeleted { deletedWorlds.enqueue(it, Unit) }
        val repository = SurveillanceRepository(database.dataSource)

        loader = SurveillanceLoader(
            repository,
            blockWrites,
            database.loaderExecutor,
            sectionType,
            LOGGER,
            database.sectionLoadMetrics,
        )
        horizons.chunkStoreRegistry.registerSystem(EnsureSurveillanceSectionSystem(sectionType))
        horizons.chunkStoreRegistry.registerSystem(SurveillanceSectionLoadSystem(sectionType, loader))

        val reinforcement = horizons.reinforcementModule.service
        service = SurveillanceService(
            sectionType,
            blockWrites,
            logWrites,
            repository,
            database.loaderExecutor,
            horizons.groupsModule.service,
            reinforcement.store,
            config,
        )
        reinforcement.hooks.addListener(service)

        val systemMetrics = horizons.metricsModule.systemMetrics
        val entry = SurveillanceEntrySystem(service)
        horizons.entityStoreRegistry.registerSystem(entry)
        horizons.entityStoreRegistry.registerSystem(SurveillanceBreakSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(SurveillancePlaceSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(SurveillanceUseSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(SurveillanceContainerSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(SurveillanceDeathSystem(service))

        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) {
            entry.forget(it.playerRef.uuid)
            service.forget(it.playerRef.uuid)
        }

        horizons.groupsModule.service.permissions.register(
            PermissionSection("surveillance", SurveillancePermission.entries, ::surveillanceTranslation),
        )

        val menu = horizons.menuModule
        menu.register(
            MenuTab(MENU_TAB, surveillanceTranslation("tab.title"), "Pages/Surveillance/SurveillanceTab.ui") {
                SurveillanceTabPage(it)
            },
        )
        horizons.commandRegistry.registerCommand(OpenMenuCommand(menu, MENU_TAB, "Manage your Sentries and Sentinels"))

        cleanup = SurveillanceCleanup(repository, config).also { it.start() }
    }

    override fun shutdown() {
        if (::cleanup.isInitialized) cleanup.close()
        if (::loader.isInitialized) loader.close()
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("SurveillanceModule")

        const val MENU_TAB = "surveillance"
    }
}
