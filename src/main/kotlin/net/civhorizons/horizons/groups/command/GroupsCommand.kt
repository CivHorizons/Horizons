package net.civhorizons.horizons.groups.command

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.command.system.CommandContext
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.groups.GroupsModule
import net.civhorizons.horizons.menu.MenuModule

/**
 * Opens the Horizons menu on the Groups tab. Groups are managed entirely through the GUI, so there are no subcommands.
 */
class GroupsCommand(private val menu: MenuModule) : AbstractPlayerCommand("groups", "Interact with groups") {

    init {
        addAliases("group")
        // Commands default to an op-only permission node; let every player use this one
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADVENTURER)
    }

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        menu.open(ref, store, playerRef, GroupsModule.MENU_TAB)
    }
}
