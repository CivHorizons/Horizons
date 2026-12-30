package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import net.civhorizons.horizons.moderation.ModerationService
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.RecordEntry
import net.civhorizons.horizons.moderation.model.Warning
import java.util.UUID

/**
 * How the bans and warnings on a record are described, wherever they are shown.
 */
class EntryText(
    private val text: ModerationText,
    private val service: ModerationService,
    private val names: PlayerNames,
) {
    /**
     * Set the labels every row for [entry] has: what was given, and for a ban, whether it still runs.
     */
    fun set(commands: UICommandBuilder, row: String, entry: RecordEntry, now: Long) {
        commands.set("$row #Type.Text", text.given(entry.penalty))
        commands.set("$row #Reason.Text", entry.reason)
        when (entry) {
            is Warning -> {
                commands.set("$row #Type.Style.TextColor", WARNING_COLOR)
                commands.setOptional("$row #State", null)
            }
            is Ban -> {
                val isActive = entry.isActive(now)
                commands.setOptional("$row #State", state(entry, now))
                commands.set("$row #State.Style.TextColor", if (isActive) ACTIVE_COLOR else OVER_COLOR)
            }
        }
    }

    private fun state(ban: Ban, now: Long): String {
        val key = when {
            ban.isActive(now) -> "entry.active"
            ban.lift != null -> "entry.lifted"
            else -> "entry.ended"
        }
        return text.get(key, "scope" to text.get("scope.short.${ban.scope.name.lowercase()}"))
    }

    /**
     * The name of the offense [entry] was for, or its saved id if the offense is no longer in the config.
     */
    fun offense(entry: RecordEntry): String {
        val id = entry.offense ?: return text.get("entry.nooffense")
        return service.offenses[id]?.name ?: id
    }

    /**
     * The name of a staff member, or that they are unknown.
     */
    fun staff(id: UUID?): String = id?.let { names.find(it).name } ?: text.get("staff.unknown")

    private companion object {
        const val ACTIVE_COLOR = "#d9594c"
        const val OVER_COLOR = "#8c9bab"
        const val WARNING_COLOR = "#e0a63a"
    }
}
