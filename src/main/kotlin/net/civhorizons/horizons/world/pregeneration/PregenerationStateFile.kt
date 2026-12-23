package net.civhorizons.horizons.world.pregeneration

import org.bson.BsonBoolean
import org.bson.BsonDocument
import org.bson.BsonInt32
import org.bson.BsonInvalidOperationException
import org.bson.json.JsonParseException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * A pregeneration that hasn't finished.
 */
data class PregenerationState(val radius: Int, val paused: Boolean)

/**
 * The unfinished pregeneration of a world, kept in the world's folder. The finished columns are in the world itself.
 */
class PregenerationStateFile(worldFolder: Path) {

    private val file = worldFolder.resolve("horizons-pregeneration.json")
    private val partial = worldFolder.resolve("horizons-pregeneration.json.tmp")

    /**
     * The saved state, or null if there is none or it can't be understood.
     */
    fun read(): PregenerationState? {
        if (!Files.exists(file)) return null
        return try {
            val document = BsonDocument.parse(Files.readString(file))
            PregenerationState(document.getInt32(RADIUS).value, document.getBoolean(PAUSED).value)
                .takeIf { it.radius in 0..PregenerationArea.MAX_RADIUS }
        } catch (_: JsonParseException) {
            null
        } catch (_: BsonInvalidOperationException) {
            null
        }
    }

    fun write(state: PregenerationState) {
        val document = BsonDocument(RADIUS, BsonInt32(state.radius)).append(PAUSED, BsonBoolean(state.paused))
        Files.writeString(partial, document.toJson())
        Files.move(partial, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    fun delete() {
        Files.deleteIfExists(file)
    }

    private companion object {
        const val RADIUS = "Radius"
        const val PAUSED = "Paused"
    }
}
