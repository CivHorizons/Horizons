package net.civhorizons.horizons.metrics

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec

class MetricsConfig(
    // Whether measurements can be read over HTTP
    var enabled: Boolean = true,
    // Address to listen on. Make sure this is not exposed to the internet.
    var address: String = DEFAULT_ADDRESS,
    var port: Int = DEFAULT_PORT,
) {
    companion object {
        const val DEFAULT_ADDRESS = "127.0.0.1"
        const val DEFAULT_PORT = 9464

        val CODEC: BuilderCodec<MetricsConfig> = BuilderCodec.builder(MetricsConfig::class.java, ::MetricsConfig)
            .append(KeyedCodec("Enabled", Codec.BOOLEAN),
                { config, enabled -> config.enabled = enabled },
                { it.enabled },
            ).add()
            .append(KeyedCodec("Address", Codec.STRING),
                { config, address -> config.address = address },
                { it.address },
            ).add()
            .append(KeyedCodec("Port", Codec.INTEGER),
                { config, port -> config.port = port },
                { it.port },
            ).add()
            .build()
    }
}
