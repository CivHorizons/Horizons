package net.civhorizons.horizons.discord.task

import com.hypixel.hytale.event.IEventBus
import com.hypixel.hytale.server.core.task.TaskRegistry
import net.civhorizons.horizons.discord.DiscordModule
import net.civhorizons.horizons.discord.data.LinkedAccountRepository
import net.civhorizons.horizons.discord.event.PlayerLinkDiscordEvent
import net.civhorizons.horizons.discord.model.LinkedAccount
import net.civhorizons.horizons.util.fireEvent
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Regularly looks for newly linked Discord accounts and fires a [PlayerLinkDiscordEvent] for each. Players link in
 * Discord, and the bot doesn't tell the game.
 *
 * @param executor reads the links, off the game threads
 */
class DiscordLinkCheck(
    private val links: LinkedAccountRepository,
    private val executor: Executor,
    private val eventBus: IEventBus,
) {
    private val isChecking = AtomicBoolean()

    // Both by the database's clock, and only used by one check at a time
    private var since = OffsetDateTime.of(1970, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)
    private var seen = emptySet<UUID>()

    fun start(registry: TaskRegistry) {
        skipExisting()
        registry.scheduleWithFixedDelay(::tick, INTERVAL_SECONDS, INTERVAL_SECONDS, TimeUnit.SECONDS)
    }

    // A task that throws is never run again
    @Suppress("TooGenericExceptionCaught")
    private fun tick() {
        // A slow database mustn't fill the executor's queue
        if (!isChecking.compareAndSet(false, true)) return
        try {
            executor.execute {
                try {
                    check()
                } catch (e: Exception) {
                    DiscordModule.LOGGER.atWarning().withCause(e).log("Looking for linked Discord accounts failed")
                } finally {
                    isChecking.set(false)
                }
            }
        } catch (e: Exception) {
            isChecking.set(false)
            DiscordModule.LOGGER.atWarning().withCause(e).log("Looking for linked Discord accounts failed")
        }
    }

    /**
     * Fire nothing for the links there are now.
     */
    fun skipExisting() {
        findNew()
    }

    /**
     * Fire an event for each link made since the last check.
     */
    fun check() = findNew().forEach { eventBus.fireEvent(PlayerLinkDiscordEvent(it.player)) }

    private fun findNew(): List<LinkedAccount> {
        val recent = links.linkedAfter(since)
        val new = recent.filter { it.id !in seen }
        seen = recent.mapTo(HashSet()) { it.id }
        // A link gets its time before it is saved, so one saved late can be older than the newest. Never earlier than
        // before, even if the newest was removed, as older links are no longer in seen.
        recent.maxOfOrNull { it.linkedAt }?.let { since = maxOf(since, it - OVERLAP) }
        return new
    }

    private companion object {
        const val INTERVAL_SECONDS = 30L
        val OVERLAP: Duration = Duration.ofMinutes(1)
    }
}
