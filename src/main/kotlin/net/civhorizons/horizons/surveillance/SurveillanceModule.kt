package net.civhorizons.horizons.surveillance

import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.util.Config
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.menu.MenuTab
import net.civhorizons.horizons.surveillance.command.SurveillanceCommand
import net.civhorizons.horizons.surveillance.component.SurveillanceSection
import net.civhorizons.horizons.surveillance.system.EnsureSurveillanceSectionSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceBreakSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceContainerSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceDeathSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceEntrySystem
import net.civhorizons.horizons.surveillance.system.SurveillancePlaceSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceSectionLoadSystem
import net.civhorizons.horizons.surveillance.system.SurveillanceUseSystem
import net.civhorizons.horizons.surveillance.ui.SurveillanceTabPage
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Sentries and Sentinels: reinforced blocks that alert their group when someone comes near, and for Sentinels, log
 * what they do.
 */
class SurveillanceModule(val horizons: Horizons, private val configHandle: Config<SurveillanceConfig>) {

    val config: SurveillanceConfig get() = configHandle.get()

    lateinit var service: SurveillanceService
        private set

    private lateinit var loader: SurveillanceLoader
    private lateinit var cleanup: ScheduledExecutorService

    fun setup() {
        LOGGER.atInfo().log("Surveillance module starting...")

        configHandle.save()

        // No codec: the live copy of a loaded section, never saved with the chunk. Postgres holds the blocks.
        val sectionType = horizons.chunkStoreRegistry.registerComponent(
            SurveillanceSection::class.java,
            ::SurveillanceSection,
        )

        // Blocks reference groups, and log entries blocks, so they register after groups, in this order
        val database = horizons.databaseModule
        val blockWrites = database.writer.register(SurveillanceBlockWriteDomain)
        val logWrites = database.writer.register(SurveillanceLogWriteDomain)
        val muteWrites = database.writer.register(SurveillanceMuteWriteDomain)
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

        val reinforcements = horizons.reinforcementModule.service.store
        service = SurveillanceService(
            sectionType,
            blockWrites,
            logWrites,
            muteWrites,
            repository,
            database.loaderExecutor,
            horizons.groupsModule.api,
            reinforcements,
        ) { config }
        service.loadMutes(repository.loadMutes())
        reinforcements.addListener(service)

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

        val menu = horizons.menuModule
        menu.register(
            MenuTab(MENU_TAB, surveillanceTranslation("tab.title"), "Pages/Surveillance/SurveillanceTab.ui") {
                SurveillanceTabPage(it)
            },
        )
        horizons.commandRegistry.registerCommand(SurveillanceCommand(menu))

        cleanup = Executors.newSingleThreadScheduledExecutor {
            Thread(it, "Horizons-SurveillanceCleanup").apply { isDaemon = true }
        }
        val interval = config.cleanupIntervalMinutes.toLong().coerceAtLeast(1)
        cleanup.scheduleWithFixedDelay({ cleanUp(repository) }, interval, interval, TimeUnit.MINUTES)
    }

    /**
     * Trim old and excess log entries, and wipe the logs of blocks left alone too long.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun cleanUp(repository: SurveillanceRepository) {
        try {
            val config = config
            val now = System.currentTimeMillis()
            val result = repository.cleanup(
                expireBefore = now - config.retentionDays * DAY_MS,
                maxEntries = config.maxLogEntries,
                abandonedBefore = now - (config.dormantAfterDays + config.deactivateAfterDays) * DAY_MS,
            )
            if (result.total > 0) {
                LOGGER.atInfo().log(
                    "Removed %d surveillance log entries: %d expired, %d over the limit, %d of abandoned blocks",
                    result.total, result.expired, result.overflow, result.abandoned,
                )
            }
        } catch (e: Exception) {
            LOGGER.atSevere().withCause(e).log("Cleaning up surveillance logs failed")
        }
    }

    fun shutdown() {
        if (::cleanup.isInitialized) cleanup.shutdownNow()
        if (::loader.isInitialized) loader.close()
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("SurveillanceModule")

        const val MENU_TAB = "surveillance"

        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
