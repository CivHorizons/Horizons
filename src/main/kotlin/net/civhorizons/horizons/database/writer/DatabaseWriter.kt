package net.civhorizons.horizons.database.writer

import net.civhorizons.horizons.database.DatabaseConfig
import net.civhorizons.horizons.database.metrics.WriterMetrics
import net.civhorizons.horizons.metrics.MetricsService
import java.sql.Connection
import java.sql.SQLException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.sql.DataSource
import kotlin.math.min

/**
 * One type of record the [DatabaseWriter] saves, such as groups or reinforcements.
 */
interface WriteDomain<K : Any, V : Any> {
    val name: String

    /**
     * Write [batch] on [connection], inside the writer's transaction. Don't commit or roll back.
     */
    fun flush(connection: Connection, batch: Map<K, V>)
}

/**
 * Saves changes to Postgres in the background, so game threads never wait on the database.
 *
 * Game code [Channel.enqueue]s a snapshot of each changed record. Changes to the same key collapse into the latest one.
 *
 * Every [DatabaseConfig.flushIntervalMs], all pending changes are written in a single transaction
 * in the order they were [register]ed.
 * Register a domain before any domain that references it, so foreign keys always hold.
 *
 * A failed flush is rolled back and retried with backoff. Its changes stay pending unless a newer change to the same
 * key arrived meanwhile.
 *
 * If the database rejects a change, its logged and dropped, and the rest are saved.
 */
class DatabaseWriter(
    private val dataSource: DataSource,
    private val intervalMs: Long,
    metricsService: MetricsService,
    private val logSevere: (message: String, cause: Throwable?) -> Unit,
) : AutoCloseable {

    /**
     * Pending changes of one domain.
     */
    inner class Channel<K : Any, V : Any> internal constructor(internal val domain: WriteDomain<K, V>) {
        private val pending = ConcurrentHashMap<K, V>()

        // Taken by the flush in progress, until it commits. Still visible to [snapshot].
        private val inFlight = ConcurrentHashMap<K, V>()

        /**
         * Save [value] under [key] at the next flush. [value] must not be changed afterwards: pass a copy.
         */
        fun enqueue(key: K, value: V) {
            pending[key] = value
            if (closed) logSevere("A ${domain.name} change to $key came after the database writer closed: lost", null)
        }

        /**
         * Every change not yet committed. Loaders lay this over what they read from the
         * database. Take it before querying, so anything missing from it was already committed.
         */
        fun snapshot(): Map<K, V> {
            // Pending first: [take] adds a change to inFlight before removing it from pending, so a change gone from
            // pending by now is in inFlight, or committed. Reading inFlight first could miss one moving between them.
            val newer = HashMap(pending)
            return HashMap(inFlight).apply { putAll(newer) }
        }

        val pendingCount: Int get() = pending.size + inFlight.size

        internal fun take(): Map<K, V> {
            val batch = HashMap<K, V>()
            for ((key, value) in pending) {
                inFlight[key] = value
                // A newer change stays pending for the next flush
                pending.remove(key, value)
                batch[key] = value
            }
            return batch
        }

        // The writer holds channels of every type in one list, so batches come back untyped. They are always
        // batches this channel's [take] returned.

        @Suppress("UNCHECKED_CAST")
        internal fun committed(batch: Map<*, *>) {
            (batch as Map<K, V>).forEach { (key, value) -> inFlight.remove(key, value) }
        }

        @Suppress("UNCHECKED_CAST")
        internal fun failed(batch: Map<*, *>) {
            (batch as Map<K, V>).forEach { (key, value) ->
                pending.putIfAbsent(key, value)
                inFlight.remove(key, value)
            }
        }

        @Suppress("UNCHECKED_CAST")
        internal fun flush(connection: Connection, batch: Map<*, *>) = domain.flush(connection, batch as Map<K, V>)
    }

    private val channels = CopyOnWriteArrayList<Channel<*, *>>()
    private val executor = Executors.newSingleThreadScheduledExecutor { Thread(it, "Horizons-DatabaseWriter") }
    private var task: ScheduledFuture<*>? = null

    // Set once the last flush at shutdown has run. Changes after that are reported as lost.
    @Volatile
    private var closed = false

    private var consecutiveFailures = 0
    private var nextAttemptAt = 0L

    private val metrics = WriterMetrics(metricsService) { channels.associate { it.domain.name to it.pendingCount } }

    val pendingCount: Int get() = channels.sumOf { it.pendingCount }

    fun <K : Any, V : Any> register(domain: WriteDomain<K, V>): Channel<K, V> =
        Channel(domain).also {
            channels.add(it)
            metrics.registered(domain.name)
        }

    fun start() {
        task = executor.scheduleWithFixedDelay(::tick, intervalMs, intervalMs, TimeUnit.MILLISECONDS)
    }

    private fun tick() {
        if (System.currentTimeMillis() < nextAttemptAt) return
        flushOnce()
    }

    /**
     * Write everything pending in one transaction. Call only on the writer thread, or in tests.
     *
     * @return false if the flush failed and its changes were put back
     */
    @Suppress("TooGenericExceptionCaught")
    internal fun flushOnce(): Boolean {
        // Last registered first: a change is enqueued after what it references, so that is in this flush too
        val batches = channels.reversed().map { it to it.take() }.reversed()
        if (batches.all { (_, batch) -> batch.isEmpty() }) return true

        val start = System.nanoTime()
        return try {
            try {
                write(batches)
            } catch (e: SQLException) {
                if (!isRejection(e)) throw e
                writeIsolated(batches)
            }
            batches.forEach { (channel, batch) -> channel.committed(batch) }
            metrics.flushed(System.nanoTime() - start)
            consecutiveFailures = 0
            nextAttemptAt = 0L
            true
        } catch (e: Exception) {
            batches.forEach { (channel, batch) -> channel.failed(batch) }
            metrics.failed()
            consecutiveFailures++
            val backoff = min(MAX_BACKOFF_MS, intervalMs shl min(consecutiveFailures, MAX_BACKOFF_SHIFT))
            nextAttemptAt = System.currentTimeMillis() + backoff
            logSevere("Database flush failed, retrying in ${backoff}ms with $pendingCount changes pending", e)
            false
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun write(batches: List<Pair<Channel<*, *>, Map<*, *>>>) = dataSource.connection.use { connection ->
        connection.autoCommit = false
        try {
            for ((channel, batch) in batches) {
                if (batch.isNotEmpty()) channel.flush(connection, batch)
            }
            connection.commit()
        } catch (e: Exception) {
            connection.rollback()
            throw e
        }
    }

    /**
     * Like [write], but each change in its own savepoint, so the ones the database rejects can be left out. Within a
     * domain, a change can depend on another in the same batch (an invite closed before its replacement is sent), so
     * rejected changes are tried again for as long as each pass saves something.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun writeIsolated(batches: List<Pair<Channel<*, *>, Map<*, *>>>) = dataSource.connection.use { connection ->
        connection.autoCommit = false
        try {
            val rejections = batches.map { (channel, batch) ->
                channel to writeChannelIsolated(connection, channel, batch)
            }
            connection.commit()
            rejections.forEach { (channel, count) -> metrics.rejected(channel.domain.name, count) }
        } catch (e: Exception) {
            connection.rollback()
            throw e
        }
    }

    /**
     * @return how many changes the database rejected
     */
    private fun writeChannelIsolated(connection: Connection, channel: Channel<*, *>, batch: Map<*, *>): Int {
        var remaining: Map<*, *> = batch
        var rejections: Map<Any?, SQLException> = emptyMap()
        while (remaining.isNotEmpty()) {
            rejections = remaining.entries.mapNotNull { (key, value) ->
                writeRow(connection, channel, key, value)?.let { key to it }
            }.toMap()
            if (rejections.size == remaining.size) break
            remaining = remaining.filterKeys { it in rejections }
        }
        rejections.forEach { (key, cause) ->
            logSevere("The database rejected a ${channel.domain.name} change to $key, dropping it", cause)
        }
        return rejections.size
    }

    /**
     * Write one change in a savepoint.
     *
     * @return why the database rejected it, or null if it was written
     */
    private fun writeRow(connection: Connection, channel: Channel<*, *>, key: Any?, value: Any?): SQLException? {
        val savepoint = connection.setSavepoint()
        return try {
            channel.flush(connection, mapOf(key to value))
            connection.releaseSavepoint(savepoint)
            null
        } catch (e: SQLException) {
            connection.rollback(savepoint)
            if (!isRejection(e)) throw e
            e
        }
    }

    /**
     * Stop the schedule and write everything still pending, waiting at most [timeoutMs]. For shutdown, once nothing
     * should be changing any more: changes enqueued after this are logged as lost.
     *
     * @return true if nothing was left unsaved
     */
    fun flushNow(timeoutMs: Long): Boolean {
        task?.cancel(false)
        val deadline = System.currentTimeMillis() + timeoutMs
        val drain = executor.submit<Boolean> {
            drainUntil(deadline)
            closed = true
            // Whatever arrived during the first drain
            drainUntil(deadline)
            pendingCount == 0
        }
        return try {
            drain.get(timeoutMs + RETRY_SLEEP_MS, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            false
        }.also { saved ->
            if (!saved) logSevere("Shutdown left $pendingCount database changes unsaved", null)
        }
    }

    private fun drainUntil(deadline: Long) {
        while (pendingCount > 0 && System.currentTimeMillis() < deadline) {
            if (!flushOnce()) Thread.sleep(RETRY_SLEEP_MS)
        }
    }

    override fun close() {
        closed = true
        task?.cancel(false)
        executor.shutdown()
        executor.awaitTermination(intervalMs, TimeUnit.MILLISECONDS)
    }

    internal companion object {
        const val MAX_BACKOFF_MS = 30_000L
        const val MAX_BACKOFF_SHIFT = 5
        const val RETRY_SLEEP_MS = 500L

        // SQLSTATE classes for a bad change rather than a bad connection: data exceptions and constraint violations
        private val REJECTION_CLASSES = setOf("22", "23")

        /**
         * True if the database refused the data itself, so retrying the same change can never succeed. Batches wrap
         * the real error, so the whole chain is searched.
         */
        fun isRejection(e: Throwable, depth: Int = 0): Boolean = depth <= MAX_CAUSE_DEPTH && (
            (e as? SQLException)?.sqlState?.take(2) in REJECTION_CLASSES ||
                listOfNotNull(e.cause, (e as? SQLException)?.nextException)
                    .any { it !== e && isRejection(it, depth + 1) }
            )

        private const val MAX_CAUSE_DEPTH = 10
    }
}
