package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.reinforcement.ReinforcementSteps
import net.civhorizons.puppet.player.Puppet
import java.util.concurrent.CompletableFuture
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Scenario steps for Sentries and Sentinels, which sit on reinforced blocks.
 */
interface SurveillanceSteps : ReinforcementSteps {

    val surveillance: SurveillanceService get() = Horizons.instance.surveillanceModule.service

    /**
     * The log of the Sentinel at [x], [y], [z], newest first, including entries not saved to the database yet.
     */
    fun sentinelLog(x: Int, y: Int, z: Int): List<LogEntry> {
        val found = onWorld { blockLocation(x, y, z)?.let(surveillance::at) }
            ?: fail("There is no Sentinel at $x, $y, $z")
        val log = CompletableFuture<List<LogEntry>?>()
        surveillance.loadLog(world, found.block.id) { log.complete(it) }
        return log.await() ?: fail("The log of the Sentinel at $x, $y, $z couldn't be loaded")
    }

    /**
     * The Sentry or Sentinel at [x], [y], [z], or null if there is none active there.
     */
    fun surveillanceAt(x: Int, y: Int, z: Int): SurveillanceService.Found? =
        onWorld { blockLocation(x, y, z)?.let(surveillance::at) }

    /**
     * Expect the Sentinel at [x], [y], [z] not to log [player] doing any of [actions] during [during].
     */
    @Suppress("LongParameterList")
    fun expectNotLogged(
        x: Int,
        y: Int,
        z: Int,
        player: Puppet,
        vararg actions: LogAction,
        during: Duration = 1.seconds,
    ) = expect("the Sentinel at $x, $y, $z doesn't log ${player.name}: ${actions.joinToString { it.name }}") {
        val deadline = System.currentTimeMillis() + during.inWholeMilliseconds
        do {
            val logged = sentinelLog(x, y, z).filter { it.player == player.uuid && it.action in actions }
            if (logged.isNotEmpty()) fail("It logged ${logged.joinToString { it.action.name.lowercase() }}")
            Thread.sleep(POLL_MS)
        } while (System.currentTimeMillis() < deadline)
    }

    /**
     * Expect the Sentinel at [x], [y], [z] to log [player] doing each of [actions], within [within]. Other entries
     * don't matter.
     */
    @Suppress("LongParameterList")
    fun expectLogged(
        x: Int,
        y: Int,
        z: Int,
        player: Puppet,
        vararg actions: LogAction,
        within: Duration = 2.seconds,
    ) {
        val expected = actions.toSet()
        var logged = emptySet<LogAction>()
        eventually(
            "the Sentinel at $x, $y, $z logs ${player.name}: ${expected.joinToString { it.name.lowercase() }}",
            within,
            explain = { "Missing: ${(expected - logged).joinToString { it.name.lowercase() }}" },
        ) {
            logged = sentinelLog(x, y, z).filter { it.player == player.uuid }.map { it.action }.toSet()
            logged.containsAll(expected)
        }
    }

    private companion object {
        const val POLL_MS = 100L
    }
}
