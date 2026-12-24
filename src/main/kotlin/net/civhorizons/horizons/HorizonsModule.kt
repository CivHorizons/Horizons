package net.civhorizons.horizons

import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.server.core.util.Config
import kotlin.properties.ReadOnlyProperty

/**
 * An isolated part of the plugin with its own config, api, and feature set.
 */
abstract class HorizonsModule(protected val horizons: Horizons) {

    private val name = javaClass.simpleName
    private val configFiles = mutableListOf<Config<*>>()

    /**
     * The module's config, read from the file at [path] in the plugin's folder.
     */
    protected fun <T> configFile(path: String, codec: BuilderCodec<T>): ReadOnlyProperty<HorizonsModule, T> {
        val file = horizons.openConfig(path, codec)
        configFiles += file
        return ReadOnlyProperty { _, _ -> file.get() }
    }

    /**
     * Write the default config files if they don't exist then run the module's [setup].
     */
    fun start() {
        Horizons.LOGGER.getSubLogger(name).atInfo().log("${name.removeSuffix("Module")} module starting...")
        configFiles.forEach { it.save() }
        setup()
    }

    /**
     * Load data, and register systems, commands and listeners.
     */
    protected abstract fun setup()

    /**
     * Called when the server stops, even if [setup] failed or never ran.
     */
    open fun shutdown() = Unit
}
