package net.civhorizons.horizons.groups

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.groups.data.GroupInviteWriteDomain
import net.civhorizons.horizons.groups.data.GroupRepository
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.event.GroupUsernameRefreshListener
import net.civhorizons.horizons.groups.event.PendingGroupInviteListener
import net.civhorizons.horizons.groups.ui.GroupsHomePage
import net.civhorizons.horizons.groups.ui.groupsTranslation
import net.civhorizons.horizons.menu.command.OpenMenuCommand
import net.civhorizons.horizons.menu.ui.MenuTab

class GroupsModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: GroupsConfig by configFile("Config/Groups", GroupsConfig.CODEC)

    lateinit var api: GroupsAPI
        private set

    override fun setup() {
        // Groups belong to the universe, not a world. Registered first on the writer, since invites and
        // reinforcements reference them.
        val database = horizons.databaseModule
        api = GroupsAPI(
            GroupRepository(database.dataSource),
            database.writer.register(GroupWriteDomain),
            database.writer.register(GroupInviteWriteDomain),
            config.maxSubgroupDepth,
            config.maxTopLevelGroups,
        )
        api.load()
        val deleted = api.getGroups().values.count { it.deleted }
        LOGGER.atInfo().log("${api.getGroups().size} groups loaded from the database, $deleted of them deleted")

        val usernameRefreshListener = GroupUsernameRefreshListener(api)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) {
            usernameRefreshListener.onPlayerReady(it)
        }
        val pendingInviteListener = PendingGroupInviteListener(api)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) {
            pendingInviteListener.onPlayerReady(it)
        }

        val menu = horizons.menuModule
        menu.register(
            MenuTab(MENU_TAB, groupsTranslation("ui.list.title"), "Pages/Groups/GroupsTab.ui", ::GroupsHomePage)
        )
        horizons.commandRegistry.registerCommand(OpenMenuCommand(menu, MENU_TAB, "Interact with groups", "group"))
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("GroupsModule")

        const val MENU_TAB = "groups"
    }
}
