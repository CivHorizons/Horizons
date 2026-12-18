package net.civhorizons.horizons.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import org.postgresql.ds.PGSimpleDataSource
import javax.sql.DataSource

/**
 * Connecting to Postgres and migrating its schema. Kept apart from [DatabaseModule] so tests can use it without a
 * running server.
 */
object Postgres {
    /**
     * A pool for [config]. Fails straight away if the database can't be reached.
     */
    fun createPool(config: DatabaseConfig): HikariDataSource {
        // A DataSource rather than a JDBC URL, since DriverManager can't see drivers in a plugin's classloader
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
                // Throw from the constructor if the first connection fails
                initializationFailTimeout = 1
            },
        )
    }

    /**
     * Bring the schema up to date with the migrations in db/migration.
     */
    fun migrate(dataSource: DataSource) {
        Flyway.configure(Postgres::class.java.classLoader)
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .load()
            .migrate()
    }
}
