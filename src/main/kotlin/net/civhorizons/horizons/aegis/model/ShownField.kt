package net.civhorizons.horizons.aegis.model

import java.util.UUID

/**
 * An Aegis field over a player, as they are told of it.
 *
 * @param group the group it belongs to. Don't show it to the player: that is what [path] is for.
 * @param path the path of the group, or null if the player isn't in it
 */
data class ShownField(val kind: AegisKind, val group: UUID, val path: String?)
