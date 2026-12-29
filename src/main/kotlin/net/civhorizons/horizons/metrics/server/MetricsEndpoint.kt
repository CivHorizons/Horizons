package net.civhorizons.horizons.metrics.server

import io.prometheus.metrics.exporter.httpserver.HTTPServer
import net.civhorizons.horizons.metrics.MetricsAPI

/**
 * Serves Prometheus [MetricsAPI] over HTTP at `/metrics
 */
class MetricsEndpoint(metricsApi: MetricsAPI, address: String, port: Int) : AutoCloseable {

    private val server: HTTPServer = HTTPServer.builder()
        .hostname(address)
        .port(port)
        .registry(metricsApi.registry)
        .buildAndStart()

    val port: Int get() = server.port

    override fun close() = server.close()
}
