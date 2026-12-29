package net.civhorizons.horizons.metrics

import net.civhorizons.horizons.metrics.server.MetricsEndpoint
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals

/**
 * Metrics for one test, which fail it if any can't be registered or read.
 */
fun testMetrics() = MetricsService { message, cause -> throw AssertionError(message, cause) }

/**
 * What a collector reads from these metrics.
 */
fun MetricsService.readOverHttp(): String = MetricsEndpoint(this, "127.0.0.1", 0).use { endpoint ->
    val request = HttpRequest.newBuilder(URI("http://127.0.0.1:${endpoint.port}/metrics")).build()
    val response = HttpClient.newHttpClient().use { it.send(request, HttpResponse.BodyHandlers.ofString()) }
    assertEquals(200, response.statusCode())
    response.body()
}
