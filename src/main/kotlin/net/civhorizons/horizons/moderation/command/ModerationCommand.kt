package net.civhorizons.horizons.moderation.command

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.command.system.CommandContext
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.moderation.ModerationModule
import net.civhorizons.horizons.moderation.ui.ModerationPage

/**
 * `/moderation` opens the moderation page. For moderators and admins.
 */
class ModerationCommand : AbstractPlayerCommand("moderation", "Look up, warn, ban and unban players") {

    init {
        requirePermission(ModerationModule.PERMISSION)
    }

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        store.getComponent(ref, Player.getComponentType())?.pageManager
            ?.openCustomPage(ref, store, ModerationPage(playerRef))
    }
}
