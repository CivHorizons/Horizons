package net.civhorizons.horizons.world.deletion

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.ExtraInfo
import com.hypixel.hytale.codec.codecs.UUIDBinaryCodec
import org.bson.BsonDocument
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID
import kotlin.io.path.name
import kotlin.io.path.readAttributes
import kotlin.io.path.readText
import kotlin.io.path.useDirectoryEntries

/**
 * The worlds saved in the folder [root], or in folders within it, loaded or not.
 */
class SavedWorlds(private val root: () -> Path) {

    /**
     * Whether [world] is saved in any folder, by its config or that config's backup. Reads the disk.
     *
     * Throws if any folder or config can't be read, or a config names no world, since that may be the one.
     */
    fun contains(world: UUID): Boolean {
        repeat(RETRIES) {
            try {
                return search(root(), world)
            } catch (_: NoSuchFileException) {
                // Another world was deleted, or a config saved, while looking. A broken link never gets past this.
                Thread.sleep(RETRY_MILLIS)
            }
        }
        return search(root(), world)
    }

    private fun search(root: Path, world: UUID): Boolean {
        val seen = HashSet<Path>()
        val left = ArrayDeque<Path>().apply { addLast(root) }
        while (left.isNotEmpty()) {
            val folder = left.removeLast()
            // Links can lead back to a folder already searched
            if (!seen.add(folder.toRealPath())) continue

            val entries = folder.useDirectoryEntries { it.toList() }
            val configs = entries.filter { it.name in CONFIGS }
            if (configs.any { readWorld(it) == world }) return true

            val (data, others) = entries
                .filter { it.readAttributes<BasicFileAttributes>().isDirectory }
                .partition { folder != root && isWorldData(it) }
            if (configs.isEmpty() && data.isNotEmpty()) throw IOException("$folder holds a world with no config")
            others.forEach(left::addLast)
        }
        return false
    }

    // Unless it may be a world itself, which happens to have such a name
    private fun isWorldData(folder: Path): Boolean =
        folder.name in WORLD_DATA && CONFIGS.all { Files.notExists(folder.resolve(it)) }

    /**
     * The world [config] is of. Hytale's own loading makes up a new one when it can't tell.
     */
    private fun readWorld(config: Path): UUID {
        val text = config.readText()
        return try {
            val id = BsonDocument.parse(text).getValue("UUID")
            if (id.isString) {
                UUIDBinaryCodec.uuidFromHex(id.asString().value)
            } else {
                Codec.UUID_BINARY.decode(id, ExtraInfo.THREAD_LOCAL.get())
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
            throw IOException("$config names no world", e)
        }
    }

    private companion object {
        // Hytale moves an old config.bson to config.json as it loads
        val CONFIGS = setOf("config.json", "config.json.bak", "config.bson")

        // What a world keeps beside its config, some of it large
        val WORLD_DATA = setOf("db", "chunks", "resources")

        const val RETRIES = 5
        const val RETRY_MILLIS = 50L
    }
}
