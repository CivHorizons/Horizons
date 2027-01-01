package net.civhorizons.horizons.groups

import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.event.events.player.PlayerConnectEvent
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.groups.data.GroupEventLog
import net.civhorizons.horizons.groups.data.GroupEventWriteDomain
import net.civhorizons.horizons.groups.data.GroupInviteWriteDomain
import net.civhorizons.horizons.groups.data.GroupRepository
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.data.PlayerGroupSettingsWriteDomain
import net.civhorizons.horizons.groups.listener.GroupUsernameRefreshListener
import net.civhorizons.horizons.groups.listener.MapVisibilityListener
import net.civhorizons.horizons.groups.listener.PendingGroupInviteListener
import net.civhorizons.horizons.groups.model.GroupPermission
import net.civhorizons.horizons.groups.model.PermissionSection
import net.civhorizons.horizons.groups.ui.GroupsHomePage
import net.civhorizons.horizons.groups.ui.groupsTranslation
import net.civhorizons.horizons.menu.command.OpenMenuCommand
import net.civhorizons.horizons.menu.ui.MenuTab

class GroupsModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: GroupsConfig by configFile("Config/Groups", GroupsConfig.CODEC)

    lateinit var service: GroupsService
        private set

    override fun setup() {
        // Groups belong to the universe, not a world. Registered first on the writer, since invites and
        // reinforcements reference them.
        val database = horizons.databaseModule
        service = GroupsService(
            GroupRepository(database.dataSource),
            database.writer.register(GroupWriteDomain),
            database.writer.register(GroupInviteWriteDomain),
            GroupEventLog(database.writer.register(GroupEventWriteDomain)),
            database.writer.register(PlayerGroupSettingsWriteDomain),
            HytaleServer.get().eventBus,
            config.maxSubgroupDepth,
            config.maxTopLevelGroups,
        )
        service.permissions.register(PermissionSection("groups", GroupPermission.entries, ::groupsTranslation))
        service.load()
        val deleted = service.getGroups().values.count { it.deleted }
        LOGGER.atInfo().log("${service.getGroups().size} groups loaded from the database, $deleted of them deleted")

        val usernameRefreshListener = GroupUsernameRefreshListener(service)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) {
            usernameRefreshListener.onPlayerReady(it)
        }
        val pendingInviteListener = PendingGroupInviteListener(service)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) {
            pendingInviteListener.onPlayerReady(it)
        }

        val mapVisibilityListener = MapVisibilityListener(service)
        horizons.eventRegistry.registerGlobal(PlayerConnectEvent::class.java) {
            mapVisibilityListener.onPlayerConnect(it)
        }

        val menu = horizons.menuModule
        menu.register(
            MenuTab(MENU_TAB, groupsTranslation("ui.list.title"), "Pages/Groups/GroupsTab.ui", open = ::GroupsHomePage)
        )
        horizons.commandRegistry.registerCommand(OpenMenuCommand(menu, MENU_TAB, "Interact with groups", "group"))
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("GroupsModule")

        const val MENU_TAB = "groups"
    }
}
