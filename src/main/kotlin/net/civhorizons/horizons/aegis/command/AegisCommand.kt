package net.civhorizons.horizons.aegis.command

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.command.system.CommandContext
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.aegis.AegisModule
import net.civhorizons.horizons.menu.MenuModule

/**
 * `/aegis` opens the Horizons menu on the Aegis tab.
 */
class AegisCommand(private val menu: MenuModule) : AbstractPlayerCommand("aegis", "Manage your Aegis blocks") {

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADVENTURER)
    }

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        menu.open(ref, store, playerRef, AegisModule.MENU_TAB)
    }
}
