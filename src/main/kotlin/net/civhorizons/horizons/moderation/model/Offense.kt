package net.civhorizons.horizons.moderation.model

import kotlin.time.Duration

/**
 * Something players are penalized for, with its standard penalties, from the first step to the last.
 *
 * @param id what bans and warnings for it are saved with
 * @param name as shown to players
 * @param scopes what its bans can keep the player out of. With several, whoever gives the ban picks one.
 */
data class Offense(val id: String, val name: String, val scopes: Set<BanScope>, val penalties: List<Penalty>)

/**
 * What a player is given for an [Offense].
 */
sealed interface Penalty {
    data object Warning : Penalty
    data class TemporaryBan(val length: Duration) : Penalty
    data object PermanentBan : Penalty
}
