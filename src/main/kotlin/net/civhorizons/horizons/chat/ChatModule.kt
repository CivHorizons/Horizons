package net.civhorizons.horizons.chat

import com.hypixel.hytale.server.core.event.events.player.PlayerChatEvent
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.chat.command.GroupChatCommand
import net.civhorizons.horizons.chat.event.LocalChatListener
import net.civhorizons.horizons.chat.task.Announcements

class ChatModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: ChatConfig by configFile("Config/Chat", ChatConfig.CODEC)

    lateinit var announcements: Announcements
        private set

    override fun setup() {
        val chatService = ChatService(horizons.groupsModule.service)
        val localChatListener = LocalChatListener()
        horizons.eventRegistry.registerAsyncGlobal<String, PlayerChatEvent>(PlayerChatEvent::class.java) { future ->
            future.thenApply { event ->
                // Chat goes to the sender's focused group, or stays local
                if (!chatService.onPlayerChat(event)) localChatListener.onPlayerChat(event)
                event
            }
        }
        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) {
            chatService.unfocus(it.playerRef)
        }

        horizons.commandRegistry.registerCommand(GroupChatCommand(chatService))

        announcements = Announcements(config.announcements)
        announcements.start(horizons.taskRegistry)
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("ChatModule")
    }
}
