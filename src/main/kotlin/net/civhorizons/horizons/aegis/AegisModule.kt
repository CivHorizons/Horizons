package net.civhorizons.horizons.aegis

import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters
import com.hypixel.hytale.server.core.io.adapter.PacketFilter
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketWatcher
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.aegis.data.AegisIndex
import net.civhorizons.horizons.aegis.data.AegisRepository
import net.civhorizons.horizons.aegis.data.AegisWriteDomain
import net.civhorizons.horizons.aegis.map.ClaimMap
import net.civhorizons.horizons.aegis.map.ClaimMapSystem
import net.civhorizons.horizons.aegis.map.LabelFont
import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.horizons.aegis.model.AegisKind
import net.civhorizons.horizons.aegis.model.AegisPermission
import net.civhorizons.horizons.aegis.system.AegisChangeSystem
import net.civhorizons.horizons.aegis.system.AegisEntrySystem
import net.civhorizons.horizons.aegis.system.AegisPlaceSystem
import net.civhorizons.horizons.aegis.system.AegisUseSystem
import net.civhorizons.horizons.aegis.ui.AegisTabPage
import net.civhorizons.horizons.aegis.ui.aegisTranslation
import net.civhorizons.horizons.database.writer.DeletedWorldDomain
import net.civhorizons.horizons.groups.model.PermissionSection
import net.civhorizons.horizons.menu.command.OpenMenuCommand
import net.civhorizons.horizons.menu.ui.MenuTab

/**
 * Aegis: reinforced blocks whose fields stop non-members building or claiming around them.
 */
class AegisModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: AegisConfig by configFile("Config/Aegis", AegisConfig.CODEC)

    lateinit var service: AegisService
        private set

    private var mapFilter: PacketFilter? = null

    override fun setup() {
        // An Aegis references its group, so this registers after groups
        val database = horizons.databaseModule
        val writes = database.writer.register(AegisWriteDomain)
        val deletedWorlds = database.writer.register(DeletedWorldDomain("aegis"))

        val reinforcement = horizons.reinforcementModule.service
        service = AegisService(AegisIndex(), writes, horizons.groupsModule.service, reinforcement.store, config)

        // Fields reach well past their own chunk, so every Aegis is loaded now. A failure stops the server rather
        // than leave fields down.
        val loaded = AegisRepository(database.dataSource).loadAll()
        service.load(loaded)
        LOGGER.atInfo().log("Loaded %d Aegis", loaded.size)
        horizons.worldModule.deletions.onDeleted {
            service.forgetWorld(it)
            deletedWorlds.enqueue(it, Unit)
        }

        reinforcement.hooks.addListener(service)
        reinforcement.hooks.addGuard(service)
        reinforcement.hooks.addFlowGuard(service)

        val systemMetrics = horizons.metricsModule.systemMetrics
        horizons.entityStoreRegistry.registerSystem(AegisPlaceSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(AegisChangeSystem(service, systemMetrics))
        horizons.entityStoreRegistry.registerSystem(AegisUseSystem(service, systemMetrics))

        val entry = AegisEntrySystem(service)
        val claimMap = ClaimMap(LabelFont.load())
        horizons.entityStoreRegistry.registerSystem(entry)
        horizons.entityStoreRegistry.registerSystem(ClaimMapSystem(service, claimMap))
        mapFilter = PacketAdapters.registerOutbound(PlayerPacketWatcher(claimMap::onSent))
        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) {
            entry.forget(it.playerRef.uuid)
            claimMap.forget(it.playerRef.uuid)
        }

        horizons.groupsModule.service.permissions.register(
            PermissionSection("aegis", AegisPermission.entries, ::aegisTranslation),
        )

        val menu = horizons.menuModule
        menu.register(MenuTab(MENU_TAB, aegisTranslation("tab.title"), "Pages/Aegis/AegisTab.ui") { AegisTabPage(it) })
        horizons.commandRegistry.registerCommand(OpenMenuCommand(menu, MENU_TAB, "Manage your Aegis blocks"))

        // Aegis blocks sit flush against solid neighbours and show their crystals on open faces
        horizons.worldModule.shapes.register(*AegisKind.entries.map { it.blockId }.toTypedArray())
    }

    override fun shutdown() {
        mapFilter?.let(PacketAdapters::deregisterOutbound)
    }

    companion object {
        const val MENU_TAB = "aegis"

        val LOGGER = Horizons.LOGGER.getSubLogger("AegisModule")
    }
}
