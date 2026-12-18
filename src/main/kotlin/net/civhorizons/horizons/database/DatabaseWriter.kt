package net.civhorizons.horizons.database

import java.sql.Connection
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicLong
import javax.sql.DataSource
import kotlin.math.min

/**
 * One kind of record the [DatabaseWriter] saves, such as groups or reinforcements.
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
 * Game code [Channel.enqueue]s a snapshot of each changed record. Changes to the same key collapse into the latest
 * one, and every [DatabaseConfig.flushIntervalMs] all pending changes are written in a single transaction, one
 * domain after another in the order they were [register]ed. Register a domain before any domain that references it,
 * so foreign keys always hold.
 *
 * A failed flush is rolled back and retried with backoff. Its changes stay pending unless a newer change to the same
 * key arrived meanwhile.
 */
class DatabaseWriter(
    private val dataSource: DataSource,
    private val intervalMs: Long,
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
        }

        /**
         * Every change not yet committed, the newest per key. Loaders lay this over what they read from the
         * database. Take it before querying, so anything missing from it was already committed.
         */
        fun snapshot(): Map<K, V> = HashMap(inFlight).apply { putAll(pending) }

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

        internal fun committed(batch: Map<K, V>) {
            batch.forEach { (key, value) -> inFlight.remove(key, value) }
        }

        internal fun failed(batch: Map<K, V>) {
            batch.forEach { (key, value) ->
                pending.putIfAbsent(key, value)
                inFlight.remove(key, value)
            }
        }

        internal fun flush(connection: Connection, batch: Map<K, V>) = domain.flush(connection, batch)
    }

    private val channels = CopyOnWriteArrayList<Channel<*, *>>()
    private val executor = Executors.newSingleThreadScheduledExecutor { Thread(it, "Horizons-DatabaseWriter") }
    private var task: ScheduledFuture<*>? = null

    private var consecutiveFailures = 0
    private var nextAttemptAt = 0L

    val flushCount = AtomicLong()
    val failureCount = AtomicLong()
    val lastFlushNanos = AtomicLong()

    val pendingCount: Int get() = channels.sumOf { it.pendingCount }

    fun <K : Any, V : Any> register(domain: WriteDomain<K, V>): Channel<K, V> =
        Channel(domain).also { channels.add(it) }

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
        val batches = channels.map { it to it.take() }
        if (batches.all { (_, batch) -> batch.isEmpty() }) return true

        val start = System.nanoTime()
        return try {
            write(batches)
            batches.forEach { (channel, batch) -> commitChannel(channel, batch) }
            lastFlushNanos.set(System.nanoTime() - start)
            flushCount.incrementAndGet()
            consecutiveFailures = 0
            nextAttemptAt = 0L
            true
        } catch (e: Exception) {
            batches.forEach { (channel, batch) -> failChannel(channel, batch) }
            failureCount.incrementAndGet()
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
                if (batch.isNotEmpty()) flushChannel(channel, connection, batch)
            }
            connection.commit()
        } catch (e: Exception) {
            connection.rollback()
            throw e
        }
    }

    /**
     * Stop the schedule and write everything still pending, waiting at most [timeoutMs]. For shutdown.
     *
     * @return true if nothing was left unsaved
     */
    fun flushNow(timeoutMs: Long): Boolean {
        task?.cancel(false)
        val deadline = System.currentTimeMillis() + timeoutMs
        val drain = executor.submit<Boolean> {
            while (pendingCount > 0 && System.currentTimeMillis() < deadline) {
                if (!flushOnce()) Thread.sleep(RETRY_SLEEP_MS)
            }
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

    override fun close() {
        task?.cancel(false)
        executor.shutdown()
        executor.awaitTermination(intervalMs, TimeUnit.MILLISECONDS)
    }

    // Each channel keeps its own key and value types, which a list of them can't express
    @Suppress("UNCHECKED_CAST")
    private fun flushChannel(channel: Channel<*, *>, connection: Connection, batch: Map<*, *>) =
        (channel as Channel<Any, Any>).flush(connection, batch as Map<Any, Any>)

    @Suppress("UNCHECKED_CAST")
    private fun commitChannel(channel: Channel<*, *>, batch: Map<*, *>) =
        (channel as Channel<Any, Any>).committed(batch as Map<Any, Any>)

    @Suppress("UNCHECKED_CAST")
    private fun failChannel(channel: Channel<*, *>, batch: Map<*, *>) =
        (channel as Channel<Any, Any>).failed(batch as Map<Any, Any>)

    private companion object {
        const val MAX_BACKOFF_MS = 30_000L
        const val MAX_BACKOFF_SHIFT = 5
        const val RETRY_SLEEP_MS = 500L
    }
}
