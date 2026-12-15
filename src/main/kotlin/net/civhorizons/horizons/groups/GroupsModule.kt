package net.civhorizons.horizons.groups

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import com.hypixel.hytale.server.core.universe.datastore.DiskDataStore
import com.hypixel.hytale.server.core.util.Config
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.command.GroupsCommand
import net.civhorizons.horizons.groups.resource.GroupComponent
import net.civhorizons.horizons.groups.event.GroupUsernameRefreshListener
import net.civhorizons.horizons.groups.event.PendingGroupInviteListener
import net.civhorizons.horizons.groups.ui.GroupsHomePage
import net.civhorizons.horizons.menu.MenuTab
import kotlin.io.path.createDirectories

class GroupsModule(val horizons: Horizons, private val configHandle: Config<GroupsConfig>) {

    val config: GroupsConfig get() = configHandle.get()

    typealias GroupDataStore = DiskDataStore<GroupComponent>

    // Groups belong to the universe, not a world, so each one is its own file under universe/horizons/groups
    val groupStorage = GroupDataStore("horizons/groups", GroupComponent.CODEC)

    val api = GroupsAPI(groupStorage)

    fun setup() {
        LOGGER.atInfo().log("Groups module starting...")

        configHandle.save()

        groupStorage.path.createDirectories()
        api.load()
        val deleted = api.getGroups().values.count { it.deleted }
        LOGGER.atInfo().log("${api.getGroups().size} groups loaded from disk, $deleted of them deleted")

        val usernameRefreshListener = GroupUsernameRefreshListener(api)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) {
            usernameRefreshListener.onPlayerReady(it)
        }
        val pendingInviteListener = PendingGroupInviteListener(api)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) {
            pendingInviteListener.onPlayerReady(it)
        }

        horizons.menuModule.register(
            MenuTab(MENU_TAB, groupsTranslation("ui.list.title"), "Pages/Groups/GroupsTab.ui", ::GroupsHomePage)
        )
        horizons.commandRegistry.registerCommand(GroupsCommand(horizons.menuModule))
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("GroupsModule")

        const val MENU_TAB = "groups"
    }
}
