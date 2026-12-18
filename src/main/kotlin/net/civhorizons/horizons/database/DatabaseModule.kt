package net.civhorizons.horizons.database

import com.hypixel.hytale.server.core.util.Config
import com.zaxxer.hikari.HikariDataSource
import net.civhorizons.horizons.Horizons
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.sql.DataSource

/**
 * The Postgres connection pool, schema migrations, and the background writer every other module saves through.
 *
 * Set up before any module that stores data. If the database can't be reached, setup throws and the server
 * refuses to start, since running without it would leave reinforcements unenforced.
 */
class DatabaseModule(private val configHandle: Config<DatabaseConfig>) {

    val config: DatabaseConfig get() = configHandle.get()

    private lateinit var pool: HikariDataSource

    val dataSource: DataSource get() = pool

    lateinit var writer: DatabaseWriter
        private set

    /**
     * For reads off the world thread, such as loading the reinforcements of a chunk section.
     */
    lateinit var loaderExecutor: ExecutorService
        private set

    fun setup() {
        LOGGER.atInfo().log("Database module starting...")
        configHandle.save()

        val config = config
        pool = Postgres.createPool(config)
        Postgres.migrate(pool)

        loaderExecutor = Executors.newFixedThreadPool(LOADER_THREADS, numberedThreads("Horizons-DatabaseLoader"))
        writer = DatabaseWriter(pool, config.flushIntervalMs.toLong()) { message, cause ->
            LOGGER.atSevere().withCause(cause).log(message)
        }.also { it.start() }
        LOGGER.atInfo().log("Connected to ${config.resolvedUrl()}")
    }

    /**
     * Save what's pending and close the pool. Call after the worlds have stopped changing things.
     */
    fun shutdown() {
        if (!::pool.isInitialized) return
        if (::writer.isInitialized) {
            writer.flushNow(config.shutdownFlushTimeoutMs.toLong())
            writer.close()
        }
        if (::loaderExecutor.isInitialized) {
            loaderExecutor.shutdownNow()
            loaderExecutor.awaitTermination(1, TimeUnit.SECONDS)
        }
        pool.close()
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("DatabaseModule")

        private const val LOADER_THREADS = 2

        private fun numberedThreads(name: String): ThreadFactory {
            val count = AtomicInteger()
            return ThreadFactory { Thread(it, "$name-${count.incrementAndGet()}").apply { isDaemon = true } }
        }
    }
}
