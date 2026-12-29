package net.civhorizons.horizons.metrics.server

import com.hypixel.hytale.common.util.java.ManifestUtil
import com.hypixel.hytale.protocol.io.ServerListener
import com.hypixel.hytale.protocol.packets.connection.PongType
import com.hypixel.hytale.server.core.io.PacketHandler
import com.hypixel.hytale.server.core.io.ServerManager
import com.hypixel.hytale.server.core.universe.Universe
import com.hypixel.hytale.server.core.universe.world.World
import io.prometheus.metrics.instrumentation.jvm.JvmBufferPoolMetrics
import io.prometheus.metrics.instrumentation.jvm.JvmGarbageCollectorMetrics
import io.prometheus.metrics.instrumentation.jvm.JvmMemoryMetrics
import io.prometheus.metrics.instrumentation.jvm.ProcessMetrics
import net.civhorizons.horizons.metrics.MetricsService

/**
 * The health of the Hytale server, from the measurements it already takes.
 *
 * Everything is read off the world threads. Hytale's own telemetry reads the same tick lengths, entity counts and chunk
 * counts that way. They are plain fields, so a value can be a tick out of date.
 */
class ServerMetrics(private val metricsService: MetricsService) {

    fun register(horizonsVersion: String) {
        metricsService.info(
            "horizons_build_info", "The versions running",
            mapOf("version" to horizonsVersion, "hytale_version" to (ManifestUtil.getVersion() ?: "unknown")),
        )
        registerWorlds()
        registerPlayers()
        registerNetwork()
        registerJvm()
    }

    private fun registerWorlds() {
        worldGauge("hytale_world_tick_average_seconds", "Average tick length over the last minute", ::maxOf) {
            it.bufferedTickLengthMetricSet.getAverage(TICK_ONE_MINUTE) / NANOS_PER_SECOND
        }
        worldGauge("hytale_world_tick_slowest_seconds", "Longest tick in the last minute", ::maxOf) {
            it.bufferedTickLengthMetricSet.calculateMax(TICK_ONE_MINUTE) / NANOS_PER_SECOND
        }
        worldGauge("hytale_world_tick_target_seconds", "Tick length to stay under to keep up", ::minOf) {
            it.tickStepNanos / NANOS_PER_SECOND
        }
        worldGauge("hytale_world_players", "Players in the world", Double::plus) { it.playerCount.toDouble() }
        worldGauge("hytale_world_entities", "Entities in the world", Double::plus) {
            // No store until the world has started
            it.entityStore.store?.entityCount?.toDouble() ?: 0.0
        }
        worldGauge("hytale_world_loaded_chunks", "Chunks loaded in the world", Double::plus) {
            it.chunkStore.loadedChunksCount.toDouble()
        }
    }

    /**
     * A gauge with a value for each world. Temporary worlds share one, made by [combine].
     */
    private fun worldGauge(name: String, help: String, combine: (Double, Double) -> Double, value: (World) -> Double) {
        metricsService.gauge(name, help, "world") { gauge ->
            Universe.get().worlds.values
                .filter { it.isAlive }
                .map { worldLabel(it) to value(it) }
                .combineByLabel(combine)
                .forEach { (world, combined) -> gauge.call(combined, world) }
        }
    }

    private fun registerPlayers() {
        metricsService.gauge("hytale_players", "Players online") { it.call(Universe.get().playerCount.toDouble()) }
        metricsService.gauge(
            "hytale_player_ping_average_seconds",
            "Average ping of everyone online, over the last minute",
        ) {
            val pings = pings()
            if (pings.isNotEmpty()) it.call(pings.average())
        }
        metricsService.gauge("hytale_player_ping_highest_seconds", "Ping of the player with the worst connection") {
            pings().maxOrNull()?.let(it::call)
        }
    }

    /**
     * Each player's average ping over the last minute, in seconds. Players without one yet are left out.
     */
    private fun pings(): List<Double> = Universe.get().players
        .map { it.packetHandler.getPingInfo(PongType.Direct).pingMetricSet }
        .map { it.getAverage(PacketHandler.PingInfo.ONE_MINUTE_INDEX) }
        .filter { it > 0.0 }
        .map { it * PacketHandler.PingInfo.TIME_UNIT.toNanos(1) / NANOS_PER_SECOND }

    private fun registerNetwork() {
        networkTotal("hytale_network_sent_bytes_total", "Bytes sent to players") { it.wireBytesSent() }
        networkTotal("hytale_network_received_bytes_total", "Bytes received from players") { it.wireBytesReceived() }
    }

    private fun networkTotal(name: String, help: String, bytes: (ServerListener) -> Long) {
        metricsService.runningTotal(name, help) { total ->
            // Listeners that don't count their traffic report -1
            val counted = ServerManager.get().listeners.map(bytes).filter { it >= 0 }
            if (counted.isNotEmpty()) total.call(counted.sum().toDouble())
        }
    }

    private fun registerJvm() {
        metricsService.include("jvm_memory") { JvmMemoryMetrics.builder().register(it) }
        metricsService.include("jvm_buffer_pool") { JvmBufferPoolMetrics.builder().register(it) }
        metricsService.include("jvm_gc") { JvmGarbageCollectorMetrics.builder().register(it) }
        metricsService.include("process") { ProcessMetrics.builder().register(it) }
    }

    internal companion object {
        const val TEMPORARY_WORLDS = "temporary"
        private const val INSTANCE_PREFIX = "instance-"

        // World ticks are averaged over 10 seconds, 1 minute and 5 minutes
        private const val TICK_ONE_MINUTE = 1
        private const val NANOS_PER_SECOND = 1e9

        fun worldLabel(world: World): String {
            val config = world.worldConfig
            return worldLabel(world.name, config.isDeleteOnRemove || config.isDeleteOnUniverseStart)
        }

        /**
         * The label for a world. Worlds made for a while, such as portal instances, have a random id in their name, so
         * a label for each would never stop adding new ones.
         */
        fun worldLabel(name: String, deletedAfterUse: Boolean): String =
            if (deletedAfterUse || name.startsWith(INSTANCE_PREFIX)) TEMPORARY_WORLDS else name

        fun List<Pair<String, Double>>.combineByLabel(combine: (Double, Double) -> Double): Map<String, Double> =
            groupBy({ it.first }, { it.second }).mapValues { (_, values) -> values.reduce(combine) }
    }
}
