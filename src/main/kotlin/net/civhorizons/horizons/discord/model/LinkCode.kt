package net.civhorizons.horizons.discord.model

import java.security.SecureRandom
import java.util.UUID

/**
 * A code [player] can link their Discord account with.
 */
data class LinkCode(val id: UUID, val player: UUID, val code: String) {

    companion object {
        const val LENGTH = 6

        // Players type codes over by hand, so without letters and digits that look alike
        const val CHARACTERS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"

        private val RANDOM = SecureRandom()

        fun random(player: UUID): LinkCode {
            val code = String(CharArray(LENGTH) { CHARACTERS[RANDOM.nextInt(CHARACTERS.length)] })
            return LinkCode(UUID.randomUUID(), player, code)
        }
    }
}
