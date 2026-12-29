package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.reinforcement.ReinforcementSteps
import net.civhorizons.horizons.surveillance.model.LogAction
import net.civhorizons.horizons.surveillance.model.LogEntry
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import java.util.concurrent.CompletableFuture
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Scenario steps for Sentries and Sentinels, which sit on reinforced blocks.
 */
interface SurveillanceSteps : ReinforcementSteps {

    val surveillance: SurveillanceService get() = Horizons.instance.surveillanceModule.service

    /**
     * The log of the Sentinel at [at], newest first, including entries not saved to the database yet.
     */
    fun sentinelLog(at: Pos): List<LogEntry> {
        val found = onWorld { blockLocation(at)?.let(surveillance::at) } ?: fail("There is no Sentinel at $at")
        return sentinelLog(found)
    }

    /**
     * The log of [sentinel], which may be gone since it was found.
     */
    fun sentinelLog(sentinel: SurveillanceService.Found): List<LogEntry> {
        val log = CompletableFuture<List<LogEntry>?>()
        surveillance.loadLog(world, sentinel.block.id) { log.complete(it) }
        return log.await() ?: fail("The log of ${sentinel.block.name} couldn't be loaded")
    }

    /**
     * The Sentry or Sentinel at [at], or null if there is none active there.
     */
    fun surveillanceAt(at: Pos): SurveillanceService.Found? = onWorld { blockLocation(at)?.let(surveillance::at) }

    /**
     * Expect the Sentinel at [at] not to log [player] doing any of [actions] during [during].
     */
    fun expectNotLogged(at: Pos, player: Actor, vararg actions: LogAction, during: Duration = 1.seconds) =
        expect("the Sentinel at $at doesn't log ${player.name}: ${actions.joinToString { it.name }}") {
            val deadline = System.currentTimeMillis() + during.inWholeMilliseconds
            do {
                val logged = sentinelLog(at).filter { it.player == player.uuid && it.action in actions }
                if (logged.isNotEmpty()) fail("It logged ${logged.joinToString { it.action.name.lowercase() }}")
                Thread.sleep(POLL_MS)
            } while (System.currentTimeMillis() < deadline)
        }

    /**
     * Expect [sentinel], which may be gone since it was found, to log nothing at all during [during].
     */
    fun expectNothingLogged(sentinel: SurveillanceService.Found, during: Duration = 1.seconds) =
        expect("${sentinel.block.name} logs nothing") {
            val deadline = System.currentTimeMillis() + during.inWholeMilliseconds
            do {
                val logged = sentinelLog(sentinel)
                if (logged.isNotEmpty()) {
                    fail("It logged ${logged.joinToString { "${it.username}: ${it.action.name.lowercase()}" }}")
                }
                Thread.sleep(POLL_MS)
            } while (System.currentTimeMillis() < deadline)
        }

    /**
     * Expect the Sentinel at [at] to log [player] doing each of [actions], within [within]. Other entries don't
     * matter.
     */
    fun expectLogged(at: Pos, player: Actor, vararg actions: LogAction, within: Duration = 2.seconds) {
        val expected = actions.toSet()
        var logged = emptySet<LogAction>()
        eventually(
            "the Sentinel at $at logs ${player.name}: ${expected.joinToString { it.name.lowercase() }}",
            within,
            explain = { "Missing: ${(expected - logged).joinToString { it.name.lowercase() }}" },
        ) {
            logged = sentinelLog(at).filter { it.player == player.uuid }.map { it.action }.toSet()
            logged.containsAll(expected)
        }
    }

    private companion object {
        const val POLL_MS = 100L
    }
}
