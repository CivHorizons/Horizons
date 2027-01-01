package net.civhorizons.horizons.discord

import net.civhorizons.horizons.discord.data.LinkCodeRepository
import net.civhorizons.horizons.discord.data.LinkedAccountRepository
import net.civhorizons.horizons.discord.model.LinkCode
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import kotlin.time.Duration

/**
 * Gives players the codes they link their Discord accounts with, and knows who has.
 *
 * @param executor saves codes and reads links, off the game threads
 */
class DiscordService(
    private val repository: LinkCodeRepository,
    private val links: LinkedAccountRepository,
    private val executor: Executor,
    val codeLifetime: Duration,
    private val newCode: (UUID) -> LinkCode = LinkCode::random,
) {
    // Players whose code is being saved, so nobody can fill the queue
    private val saving = ConcurrentHashMap.newKeySet<UUID>()

    /**
     * Give [player] a new code, which replaces their last one. It completes once the code is saved, on another thread,
     * or fails if the code can't be saved.
     *
     * @return null if they are already being given one
     */
    fun requestCode(player: UUID): CompletableFuture<LinkCode>? {
        if (!saving.add(player)) return null
        return CompletableFuture.supplyAsync({
            try {
                createCode(player)
            } finally {
                saving.remove(player)
            }
        }, executor)
    }

    /**
     * Whether [player] has a Discord account linked now. It completes on another thread, or fails if the links can't be
     * read, as they can't without the bot. See [DiscordModule.canLink].
     */
    fun isLinked(player: UUID): CompletableFuture<Boolean> =
        CompletableFuture.supplyAsync({ links.isLinked(player) }, executor)

    private fun createCode(player: UUID): LinkCode {
        repeat(MAX_ATTEMPTS) {
            val code = newCode(player)
            if (repository.save(code, codeLifetime)) return code
        }
        error("Every new link code was already taken")
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
    }
}
