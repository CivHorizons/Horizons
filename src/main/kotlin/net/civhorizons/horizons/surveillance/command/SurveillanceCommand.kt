package net.civhorizons.horizons.surveillance.command

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.command.system.CommandContext
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.menu.MenuModule
import net.civhorizons.horizons.surveillance.SurveillanceModule

/**
 * `/surveillance` opens the Horizons menu on the Surveillance tab.
 */
class SurveillanceCommand(private val menu: MenuModule) :
    AbstractPlayerCommand("surveillance", "Manage your Sentries and Sentinels") {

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
        menu.open(ref, store, playerRef, SurveillanceModule.MENU_TAB)
    }
}
