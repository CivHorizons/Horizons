package net.civhorizons.horizons.discord.command

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.command.system.CommandContext
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.discord.DiscordModule
import net.civhorizons.horizons.discord.DiscordService
import net.civhorizons.horizons.discord.ui.discordTranslation

/**
 * `/link` gives the player a code to link their Discord account with.
 */
class LinkCommand(private val service: DiscordService) :
    AbstractPlayerCommand("link", "Link your Discord account") {

    init {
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
        val request = service.requestCode(playerRef.uuid)
        if (request == null) {
            playerRef.sendMessage(discordTranslation("link.waiting"))
            return
        }
        request.whenComplete { code, failure ->
            if (failure == null) {
                playerRef.sendMessage(
                    discordTranslation("link.code")
                        .param("code", code.code)
                        .param("minutes", service.codeLifetime.inWholeMinutes.toString()),
                )
            } else {
                DiscordModule.LOGGER.atSevere().withCause(failure)
                    .log("Couldn't give %s a link code", playerRef.username)
                playerRef.sendMessage(discordTranslation("link.failed"))
            }
        }
    }
}
