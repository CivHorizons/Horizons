package net.civhorizons.horizons.metrics

import java.net.BindException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MetricsTest {

    private val errors = mutableListOf<String>()
    private val metrics = Metrics { message, _ -> errors += message }

    private fun read(): String = MetricsEndpoint(metrics, "127.0.0.1", 0).use { endpoint ->
        val request = HttpRequest.newBuilder(URI("http://127.0.0.1:${endpoint.port}/metrics")).build()
        val response = HttpClient.newHttpClient().use { it.send(request, HttpResponse.BodyHandlers.ofString()) }
        assertEquals(200, response.statusCode())
        response.body()
    }

    @Test
    fun `counters, timings and gauges can be read over HTTP`() {
        metrics.counter("test_breaks_total", "Breaks", "material").labelValues("stone").inc()
        metrics.timing("test_flush_seconds", "Flushes").observe(0.003)
        metrics.gauge("test_pending", "Pending", "domain") { it.call(7.0, "groups") }

        val body = read()

        assertContains(body, "test_breaks_total{material=\"stone\"} 1.0")
        assertContains(body, "test_flush_seconds_bucket{le=\"0.0025\"} 0")
        assertContains(body, "test_flush_seconds_bucket{le=\"0.005\"} 1")
        assertContains(body, "test_pending{domain=\"groups\"} 7.0")
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `running totals and facts can be read over HTTP`() {
        metrics.runningTotal("test_sent_bytes_total", "Sent") { it.call(12.0) }
        metrics.info("test_build_info", "Versions", mapOf("version" to "1.2.3"))

        val body = read()

        assertContains(body, "test_sent_bytes_total 12.0")
        assertContains(body, "test_build_info{version=\"1.2.3\"} 1")
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `the endpoint works before anything is registered`() {
        assertEquals("", read())
    }

    @Test
    fun `a gauge that fails is left out, and logged once until it works again`() {
        var broken = true
        metrics.gauge("test_broken", "Broken") { if (broken) error("no value") else it.call(1.0) }
        metrics.counter("test_total", "Fine").inc()

        repeat(2) {
            val body = read()
            assertFalse("test_broken 1.0" in body)
            assertContains(body, "test_total 1.0")
        }
        assertEquals(1, errors.size)

        broken = false
        assertContains(read(), "test_broken 1.0")
        broken = true
        read()
        assertEquals(2, errors.size)
    }

    @Test
    fun `a name that is already taken is logged, and can still be recorded to`() {
        metrics.counter("test_total", "First").inc()
        metrics.counter("test_total", "Second").inc()

        assertEquals(1, errors.size)
        assertContains(read(), "test_total 1.0")
    }

    @Test
    fun `a port in use is refused`() {
        MetricsEndpoint(metrics, "127.0.0.1", 0).use { first ->
            assertFailsWith<BindException> { MetricsEndpoint(metrics, "127.0.0.1", first.port) }
        }
    }
}
