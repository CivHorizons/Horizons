package net.civhorizons.horizons.menu.command

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.command.system.CommandContext
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.menu.MenuModule

/**
 * Opens the Horizons menu on the tab the command is named after.
 */
class OpenMenuCommand(
    private val menu: MenuModule,
    private val tabId: String,
    description: String,
    vararg aliases: String,
) : AbstractPlayerCommand(tabId, description) {

    init {
        addAliases(*aliases)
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
        menu.open(ref, store, playerRef, tabId)
    }
}
