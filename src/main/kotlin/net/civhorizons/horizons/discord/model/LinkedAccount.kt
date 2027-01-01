package net.civhorizons.horizons.discord.model

import java.time.OffsetDateTime
import java.util.UUID

/**
 * A Discord account linked to [player].
 *
 * @property id the id of the code they linked with
 */
data class LinkedAccount(val id: UUID, val player: UUID, val linkedAt: OffsetDateTime)
