package net.civhorizons.horizons.surveillance

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import net.civhorizons.horizons.surveillance.model.SurveillanceKind

class SurveillanceConfig(
    // How far, in blocks, a Sentry sees in each direction. It watches a cube 2r+1 blocks across.
    var sentryRadius: Int = DEFAULT_SENTRY_RADIUS,
    // How far, in blocks, a Sentinel sees in each direction
    var sentinelRadius: Int = DEFAULT_SENTINEL_RADIUS,
    // How often, in milliseconds, each player is checked against nearby Sentries and Sentinels
    var checkIntervalMs: Int = DEFAULT_CHECK_INTERVAL_MS,
    // Least time, in seconds, between two alerts about the same player from the same block
    var alertCooldownSeconds: Int = DEFAULT_ALERT_COOLDOWN_SECONDS,
    // Days a Sentinel keeps a log entry
    var retentionDays: Int = DEFAULT_RETENTION_DAYS,
    // Most log entries a Sentinel keeps, newest first
    var maxLogEntries: Int = DEFAULT_MAX_LOG_ENTRIES,
    // Days without a member in range before a block goes dormant: no more alerts, but Sentinels still log
    var dormantAfterDays: Int = DEFAULT_DORMANT_AFTER_DAYS,
    // Further days without a member in range before a dormant block stops entirely and its log is wiped
    var deactivateAfterDays: Int = DEFAULT_DEACTIVATE_AFTER_DAYS,
    // How often, in minutes, old log entries are cleaned up
    var cleanupIntervalMinutes: Int = DEFAULT_CLEANUP_INTERVAL_MINUTES,
    // Least time, in minutes, between two saves of a block's last member visit
    var visitPersistMinutes: Int = DEFAULT_VISIT_PERSIST_MINUTES,
) {
    fun radius(kind: SurveillanceKind): Int = when (kind) {
        SurveillanceKind.SENTRY -> sentryRadius
        SurveillanceKind.SENTINEL -> sentinelRadius
    }

    val maxRadius: Int get() = maxOf(sentryRadius, sentinelRadius)

    companion object {
        const val DEFAULT_SENTRY_RADIUS = 10
        const val DEFAULT_SENTINEL_RADIUS = 5
        const val DEFAULT_CHECK_INTERVAL_MS = 250
        const val DEFAULT_ALERT_COOLDOWN_SECONDS = 60
        const val DEFAULT_RETENTION_DAYS = 14
        const val DEFAULT_MAX_LOG_ENTRIES = 500
        const val DEFAULT_DORMANT_AFTER_DAYS = 14
        const val DEFAULT_DEACTIVATE_AFTER_DAYS = 28
        const val DEFAULT_CLEANUP_INTERVAL_MINUTES = 60
        const val DEFAULT_VISIT_PERSIST_MINUTES = 10

        val CODEC: BuilderCodec<SurveillanceConfig> = BuilderCodec
            .builder(SurveillanceConfig::class.java, ::SurveillanceConfig)
            .append(KeyedCodec("SentryRadius", Codec.INTEGER),
                { config, value -> config.sentryRadius = value },
                { it.sentryRadius },
            ).add()
            .append(KeyedCodec("SentinelRadius", Codec.INTEGER),
                { config, value -> config.sentinelRadius = value },
                { it.sentinelRadius },
            ).add()
            .append(KeyedCodec("CheckIntervalMs", Codec.INTEGER),
                { config, value -> config.checkIntervalMs = value },
                { it.checkIntervalMs },
            ).add()
            .append(KeyedCodec("AlertCooldownSeconds", Codec.INTEGER),
                { config, value -> config.alertCooldownSeconds = value },
                { it.alertCooldownSeconds },
            ).add()
            .append(KeyedCodec("RetentionDays", Codec.INTEGER),
                { config, value -> config.retentionDays = value },
                { it.retentionDays },
            ).add()
            .append(KeyedCodec("MaxLogEntries", Codec.INTEGER),
                { config, value -> config.maxLogEntries = value },
                { it.maxLogEntries },
            ).add()
            .append(KeyedCodec("DormantAfterDays", Codec.INTEGER),
                { config, value -> config.dormantAfterDays = value },
                { it.dormantAfterDays },
            ).add()
            .append(KeyedCodec("DeactivateAfterDays", Codec.INTEGER),
                { config, value -> config.deactivateAfterDays = value },
                { it.deactivateAfterDays },
            ).add()
            .append(KeyedCodec("CleanupIntervalMinutes", Codec.INTEGER),
                { config, value -> config.cleanupIntervalMinutes = value },
                { it.cleanupIntervalMinutes },
            ).add()
            .append(KeyedCodec("VisitPersistMinutes", Codec.INTEGER),
                { config, value -> config.visitPersistMinutes = value },
                { it.visitPersistMinutes },
            ).add()
            .build()
    }
}
