package net.civhorizons.horizons.database.sql

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import net.civhorizons.horizons.database.DatabaseConfig
import net.civhorizons.horizons.database.metrics.PoolMetrics
import net.civhorizons.horizons.metrics.MetricsService
import org.flywaydb.core.Flyway
import org.postgresql.ds.PGSimpleDataSource
import javax.sql.DataSource

/**
 * Connecting to Postgres and migrating its schema.
 */
object Postgres {

    fun createPool(config: DatabaseConfig, metricsService: MetricsService): HikariDataSource {
        val source = PGSimpleDataSource().apply {
            setURL(config.resolvedUrl())
            user = config.resolvedUsername()
            password = config.resolvedPassword()
        }
        return HikariDataSource(
            HikariConfig().apply {
                poolName = "Horizons"
                dataSource = source
                maximumPoolSize = config.poolSize
                metricsTrackerFactory = PoolMetrics(metricsService)
                // Throw from the constructor if the first connection fails
                initializationFailTimeout = 1
            },
        )
    }


    fun migrate(dataSource: DataSource) {
        Flyway.configure(Postgres::class.java.classLoader)
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .load()
            .migrate()
    }
}
