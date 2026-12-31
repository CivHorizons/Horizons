package net.civhorizons.horizons.chat

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.event.events.player.PlayerChatEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.Universe
import net.civhorizons.horizons.chat.ui.chatTranslation
import net.civhorizons.horizons.groups.GroupsService
import net.civhorizons.horizons.groups.model.Group
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Sends chat to every online member of a group, and tracks which group each player's chat is focused on.
 */
class ChatService(val groupsService: GroupsService) {

    /**
     * The group each player's normal chat goes to, keyed by player UUID. Players without an entry use local chat.
     * Kept when they leave, so it's the same when they reconnect.
     */
    private val focus = ConcurrentHashMap<UUID, UUID>()

    fun focus(player: PlayerRef, group: Group) {
        focus[player.uuid] = group.uuid
    }

    /**
     * Returns true if the player was focused on a group.
     */
    fun unfocus(player: PlayerRef): Boolean = focus.remove(player.uuid) != null

    /**
     * The group the player's chat goes to, or null if it's local.
     */
    fun focusedGroup(player: UUID): Group? = focus[player]?.let { groupsService.getMemberGroup(player, it) }

    /**
     * Return the player's chat to local, and tell them, if they can no longer chat to the group it goes to.
     */
    fun dropLostFocus(player: PlayerRef) {
        val group = focus[player.uuid] ?: return
        if (groupsService.getMemberGroup(player, group) == null) loseFocus(player, group)
    }

    // Tells them once, even if joining and chatting both notice it
    private fun loseFocus(player: PlayerRef, group: UUID) {
        if (focus.remove(player.uuid, group)) player.sendMessage(chatTranslation("group.lost"))
    }

    /**
     * Send one message to the group, without changing the sender's focus.
     */
    fun send(sender: PlayerRef, group: Group, content: String) {
        val message = format(group, sender, content)
        recipients(sender, group).forEach { it.sendMessage(message) }
        ChatModule.LOGGER.atInfo().log("[%s] %s: %s", group.path, sender.username, content)
    }

    /**
     * Send the chat to the sender's focused group instead of local chat, or to nobody if they can no longer chat
     * to that group. Returns false if the sender isn't focused on a group, so the chat should stay local.
     */
    fun onPlayerChat(event: PlayerChatEvent): Boolean {
        val sender = event.sender
        val groupUuid = focus[sender.uuid] ?: return false
        val group = groupsService.getMemberGroup(sender, groupUuid)
        if (group == null) {
            // They left the group, or it was deleted, since focusing on it. The message was only meant for the group
            event.isCancelled = true
            loseFocus(sender, groupUuid)
        } else {
            event.targets = recipients(sender, group)
            event.formatter = PlayerChatEvent.Formatter { player, content -> format(group, player, content) }
        }
        return true
    }

    // Everyone who belongs to the group, through a parent too, but not those only on its subgroups
    private fun recipients(sender: PlayerRef, group: Group): List<PlayerRef> =
        group.members
            .mapNotNull { Universe.get().getPlayer(it) }
            .filter { !it.hiddenPlayersManager.isPlayerHidden(sender.uuid) }

    private fun format(group: Group, sender: PlayerRef, content: String): Message =
        chatTranslation("group.message")
            .param("group", group.path)
            .param("username", sender.username)
            .param("message", content)

    sealed interface Target {
        data class Found(val group: Group, val message: String) : Target
        data class NotFound(val name: String) : Target
    }

    companion object {
        /**
         * Split command text into one of [groups], named by its path, and the message after it. Names can contain
         * spaces, so the longest path that the text starts with wins, as long as a space or the end of the text
         * follows. Paths are unique, so at most one group has it.
         */
        fun findTarget(text: String, groups: Collection<Group>): Target {
            val input = text.trim()
            val best = groups.filter { input.startsWithName(it.path) }.maxByOrNull { it.path.length }
                ?: return Target.NotFound(input.substringBefore(' '))
            return Target.Found(best, input.substring(best.path.length).trim())
        }

        private fun String.startsWithName(name: String): Boolean =
            startsWith(name, ignoreCase = true) && (length == name.length || this[name.length] == ' ')
    }
}
