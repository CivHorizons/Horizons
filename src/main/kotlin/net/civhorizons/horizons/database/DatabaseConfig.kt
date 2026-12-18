package net.civhorizons.horizons.database

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec

/**
 * Connection settings for the Postgres database that holds everything Horizons adds to the world.
 *
 * The defaults match the development database in docker-compose.yml. The environment variables
 * [ENV_URL], [ENV_USER], and [ENV_PASSWORD] override the file, so production secrets need not live in it.
 */
class DatabaseConfig(
    var jdbcUrl: String = DEFAULT_URL,
    var username: String = DEFAULT_USER,
    var password: String = DEFAULT_PASSWORD,
    // Connections for loading chunks and flushing writes
    var poolSize: Int = DEFAULT_POOL_SIZE,
    // How often pending writes are flushed. Also how much a crash can lose.
    var flushIntervalMs: Int = DEFAULT_FLUSH_INTERVAL_MS,
    // How long shutdown waits for the last flush
    var shutdownFlushTimeoutMs: Int = DEFAULT_SHUTDOWN_FLUSH_TIMEOUT_MS,
) {
    fun resolvedUrl(env: Map<String, String> = System.getenv()): String = env[ENV_URL] ?: jdbcUrl

    fun resolvedUsername(env: Map<String, String> = System.getenv()): String = env[ENV_USER] ?: username

    fun resolvedPassword(env: Map<String, String> = System.getenv()): String = env[ENV_PASSWORD] ?: password

    companion object {
        const val DEFAULT_URL = "jdbc:postgresql://localhost:5432/horizons"
        const val DEFAULT_USER = "horizons"
        const val DEFAULT_PASSWORD = "horizons"
        const val DEFAULT_POOL_SIZE = 4
        const val DEFAULT_FLUSH_INTERVAL_MS = 1000
        const val DEFAULT_SHUTDOWN_FLUSH_TIMEOUT_MS = 10_000

        const val ENV_URL = "HORIZONS_DB_URL"
        const val ENV_USER = "HORIZONS_DB_USER"
        const val ENV_PASSWORD = "HORIZONS_DB_PASSWORD"

        val CODEC: BuilderCodec<DatabaseConfig> = BuilderCodec.builder(DatabaseConfig::class.java, ::DatabaseConfig)
            .append(KeyedCodec("JdbcUrl", Codec.STRING),
                { config, url -> config.jdbcUrl = url },
                { it.jdbcUrl },
            ).add()
            .append(KeyedCodec("Username", Codec.STRING),
                { config, user -> config.username = user },
                { it.username },
            ).add()
            .append(KeyedCodec("Password", Codec.STRING),
                { config, password -> config.password = password },
                { it.password },
            ).add()
            .append(KeyedCodec("PoolSize", Codec.INTEGER),
                { config, size -> config.poolSize = size },
                { it.poolSize },
            ).add()
            .append(KeyedCodec("FlushIntervalMs", Codec.INTEGER),
                { config, interval -> config.flushIntervalMs = interval },
                { it.flushIntervalMs },
            ).add()
            .append(KeyedCodec("ShutdownFlushTimeoutMs", Codec.INTEGER),
                { config, timeout -> config.shutdownFlushTimeoutMs = timeout },
                { it.shutdownFlushTimeoutMs },
            ).add()
            .build()
    }
}
