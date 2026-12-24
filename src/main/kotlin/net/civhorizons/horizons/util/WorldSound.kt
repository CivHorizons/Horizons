package net.civhorizons.horizons.util

import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent
import net.civhorizons.horizons.Horizons

/**
 * A sound event from our asset pack looked up by id the first time it's played.
 */
class WorldSound(private val id: String) {

    @Volatile
    private var index: Int? = null

    @Volatile
    private var warned = false

    /**
     * The sound's index, or null if the asset is missing
     */
    fun index(): Int? = index ?: lookUp()

    private fun lookUp(): Int? {
        // Int.MIN_VALUE is the asset map's "not found"
        val found = SoundEvent.getAssetMap().getIndex(id).takeIf { it != Int.MIN_VALUE && it != 0 }
        if (found != null) {
            index = found
        } else if (!warned) {
            warned = true
            Horizons.LOGGER.atWarning().log("Sound event $id not found; it won't be played")
        }
        return found
    }
}
