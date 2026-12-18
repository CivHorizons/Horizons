package net.civhorizons.horizons.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import org.postgresql.ds.PGSimpleDataSource
import javax.sql.DataSource

/**
 * Connecting to Postgres and migrating its schema.
 */
object Postgres {

    fun createPool(config: DatabaseConfig): HikariDataSource {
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


    fun migrate(dataSource: DataSource) {
        Flyway.configure(Postgres::class.java.classLoader)
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .load()
            .migrate()
    }
}
