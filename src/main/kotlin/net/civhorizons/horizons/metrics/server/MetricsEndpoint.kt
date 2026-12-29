package net.civhorizons.horizons.metrics.server

import io.prometheus.metrics.exporter.httpserver.HTTPServer
import net.civhorizons.horizons.metrics.MetricsService

/**
 * Serves Prometheus [MetricsService] over HTTP at `/metrics
 */
class MetricsEndpoint(metricsService: MetricsService, address: String, port: Int) : AutoCloseable {

    private val server: HTTPServer = HTTPServer.builder()
        .hostname(address)
        .port(port)
        .registry(metricsService.registry)
        .buildAndStart()

    val port: Int get() = server.port

    override fun close() = server.close()
}
