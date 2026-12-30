package net.civhorizons.horizons.database

import com.zaxxer.hikari.HikariDataSource
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.database.metrics.SectionLoadMetrics
import net.civhorizons.horizons.database.sql.Postgres
import net.civhorizons.horizons.database.writer.DatabaseWriter
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.sql.DataSource

/**
 * The Postgres connection pool, schema migrations, and the background writer every other module saves through.
 *
 * If the database can't be reached, setup throws.
 */
class DatabaseModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: DatabaseConfig by configFile("Config/Database", DatabaseConfig.CODEC)

    private lateinit var pool: HikariDataSource

    val dataSource: DataSource get() = pool

    lateinit var writer: DatabaseWriter
        private set

    /**
     * For short database work off the game threads, such as loading the reinforcements of a chunk section.
     */
    lateinit var loaderExecutor: ExecutorService
        private set

    lateinit var sectionLoadMetrics: SectionLoadMetrics
        private set

    override fun setup() {
        val config = config
        val metricsService = horizons.metricsModule.service
        sectionLoadMetrics = SectionLoadMetrics(metricsService)
        pool = Postgres.createPool(config, metricsService)
        Postgres.migrate(pool)

        loaderExecutor = Executors.newFixedThreadPool(LOADER_THREADS, numberedThreads("Horizons-DatabaseLoader"))
        writer = DatabaseWriter(pool, config.flushIntervalMs.toLong(), metricsService) { message, cause ->
            LOGGER.atSevere().withCause(cause).log(message)
        }.also { it.start() }
        LOGGER.atInfo().log("Connected to ${config.resolvedUrl()}")
    }

    /**
     * Save what's pending and close the pool. Call after the worlds have stopped changing things,
     * anything enqueued afterwards is logged as lost.
     */
    override fun shutdown() {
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
