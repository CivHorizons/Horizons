package net.civhorizons.horizons.discord

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class DiscordConfig(
    // How long a player has to enter their link code in Discord
    var linkCodeMinutes: Int = DEFAULT_LINK_CODE_MINUTES,
) {
    val linkCodeLifetime: Duration get() = linkCodeMinutes.coerceAtLeast(1).minutes

    companion object {
        const val DEFAULT_LINK_CODE_MINUTES = 10

        val CODEC: BuilderCodec<DiscordConfig> = BuilderCodec.builder(DiscordConfig::class.java, ::DiscordConfig)
            .append(KeyedCodec("LinkCodeMinutes", Codec.INTEGER),
                { config, minutes -> config.linkCodeMinutes = minutes },
                { it.linkCodeMinutes },
            ).add()
            .build()
    }
}
