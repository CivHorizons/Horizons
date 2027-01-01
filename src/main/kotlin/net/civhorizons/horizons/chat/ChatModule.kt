package net.civhorizons.horizons.chat

import com.hypixel.hytale.server.core.event.events.player.PlayerChatEvent
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.chat.command.GroupChatCommand
import net.civhorizons.horizons.chat.listener.LocalChatListener
import net.civhorizons.horizons.chat.task.Announcements
import net.civhorizons.horizons.util.onWorldThread

class ChatModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: ChatConfig by configFile("Config/Chat", ChatConfig.CODEC)

    lateinit var service: ChatService
        private set

    lateinit var announcements: Announcements
        private set

    override fun setup() {
        service = ChatService(horizons.groupsModule.service)
        val localChatListener = LocalChatListener()
        horizons.eventRegistry.registerAsyncGlobal<String, PlayerChatEvent>(PlayerChatEvent::class.java) { future ->
            future.thenApply { event ->
                // Chat goes to the sender's focused group, or stays local
                if (!service.onPlayerChat(event)) localChatListener.onPlayerChat(event)
                event
            }
        }

        // They may have lost the group while they were away
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) { event ->
            event.onWorldThread(service::dropLostFocus)
        }

        horizons.commandRegistry.registerCommand(GroupChatCommand(service))

        announcements = Announcements(config.announcements)
        announcements.start(horizons.taskRegistry)
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("ChatModule")
    }
}
