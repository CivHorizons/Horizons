package net.civhorizons.horizons.util

import com.hypixel.hytale.assetstore.JsonAsset
import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.codec.lookup.Priority
import com.hypixel.hytale.server.core.plugin.registry.CodecMapRegistry

// Taking over the game's own classes. Ours is registered under the same id, so everything already using the game's gets
// ours, and reads the same fields as the original. Each is in its module's replacements package, and named after the
// class it replaces, with Horizons in front.

/**
 * Use what [create] makes wherever an asset names [id].
 */
inline fun <B : JsonAsset<*>, reified T : B> CodecMapRegistry.Assets<B, *>.replace(
    id: String,
    original: BuilderCodec<in T>,
    noinline create: () -> T,
) {
    register(id, T::class.java, BuilderCodec.builder(T::class.java, create, original).build())
}

/**
 * Use what [create] makes wherever an asset names [id]. One that names none gets the lowest [priority].
 */
inline fun <B : Any, reified T : B> CodecMapRegistry<B, Codec<out B>>.replace(
    id: String,
    original: BuilderCodec<in T>,
    priority: Priority = Priority.NORMAL,
    noinline create: () -> T,
) {
    register(priority, id, T::class.java, BuilderCodec.builder(T::class.java, create, original).build())
}
