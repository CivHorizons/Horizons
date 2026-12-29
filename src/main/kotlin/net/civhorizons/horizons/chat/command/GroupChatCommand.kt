package net.civhorizons.horizons.chat.command

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.command.system.CommandContext
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.chat.ChatService
import net.civhorizons.horizons.chat.ChatService.Target
import net.civhorizons.horizons.chat.ui.chatTranslation
import net.civhorizons.horizons.groups.command.GroupArgType

/**
 * `/c <group> <message>` sends one message to a group, `/c <group>` sends all chat to that group,
 * and `/c` goes back to local chat.
 */
class GroupChatCommand(
    val chatService: ChatService,
) : AbstractPlayerCommand("groupchat", "Chat to one of your groups") {

    private val textArg = withRequiredArg(
        "text",
        "The group, then an optional message",
        GroupArgType("horizons-chat.command.group.usage", greedy = true) {
            chatService.groupsService.getGroups(it).values
        },
    )

    init {
        addAliases("c")
        // Commands default to an op-only permission node; let every player use this one
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADVENTURER)
        addUsageVariant(LocalChatCommand(chatService))
    }

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        val groups = chatService.groupsService.getGroups(playerRef).values
        when (val target = ChatService.findTarget(textArg.get(context), groups)) {
            is Target.NotFound -> playerRef.sendMessage(chatTranslation("group.notfound").param("name", target.name))
            is Target.Found if target.message.isEmpty() -> {
                chatService.focus(playerRef, target.group)
                playerRef.sendMessage(chatTranslation("group.focused").param("group", target.group.path))
            }
            is Target.Found -> chatService.send(playerRef, target.group, target.message)
        }
    }

    /**
     * `/c` with nothing after it
     */
    private class LocalChatCommand(val chatService: ChatService) : AbstractPlayerCommand("Return to local chat") {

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
            chatService.unfocus(playerRef)
            playerRef.sendMessage(chatTranslation("group.unfocused"))
        }
    }
}
