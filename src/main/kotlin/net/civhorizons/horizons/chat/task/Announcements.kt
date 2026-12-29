package net.civhorizons.horizons.chat.task

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.task.TaskRegistry
import com.hypixel.hytale.server.core.universe.Universe
import net.civhorizons.horizons.chat.ChatConfig
import net.civhorizons.horizons.chat.ChatModule
import net.civhorizons.horizons.chat.ui.chatTranslation
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Sends the messages in [config] to everyone online, one at a time. They go in a random order, all of them before any
 * repeats, then in a new order.
 */
class Announcements(private val config: ChatConfig.Announcements, private val random: Random = Random.Default) {

    private val messages = config.messages.filter { it.isNotBlank() }.distinct()
    private val upcoming = ArrayDeque<String>()
    private var last: String? = null

    /**
     * Send an announcement at every interval from now on, if they're enabled.
     */
    fun start(tasks: TaskRegistry) {
        if (!config.enabled) return
        val interval = config.intervalMinutes.toLong().coerceAtLeast(1)
        tasks.scheduleWithFixedDelay(::tick, interval, interval, TimeUnit.MINUTES)
    }

    // A task that throws is never run again, so a failed announcement must not escape
    @Suppress("TooGenericExceptionCaught")
    private fun tick() {
        try {
            announce()
        } catch (e: Exception) {
            ChatModule.LOGGER.atSevere().withCause(e).log("Sending an announcement failed")
        }
    }

    /**
     * Send the next announcement and return its text, or null if nobody is online or there is nothing to announce.
     */
    fun announce(): String? {
        val players = Universe.get().players
        // Checked first, so that no message is used up without anyone seeing it
        val text = (if (players.isEmpty()) null else next()) ?: return null
        val message = format(text)
        players.forEach { it.sendMessage(message) }
        return text
    }

    /**
     * The next message, or null if there are none.
     */
    @Synchronized
    fun next(): String? {
        if (upcoming.isEmpty()) {
            upcoming += messages.shuffled(random)
            // A new order can start with the message that ended the last one
            if (upcoming.size > 1 && upcoming.first() == last) upcoming += upcoming.removeFirst()
        }
        return upcoming.removeFirstOrNull()?.also { last = it }
    }

    // In gold behind a bold label, to set it apart from what players and Sentries say
    private fun format(text: String): Message = Message.join(
        chatTranslation("announcement.label").bold(true).color(LABEL_COLOR),
        Message.raw(" | ").color(LABEL_COLOR),
        Message.raw(text).color(TEXT_COLOR),
    )

    private companion object {
        const val LABEL_COLOR = "#ffcc66"
        const val TEXT_COLOR = "#ffe6b3"
    }
}
