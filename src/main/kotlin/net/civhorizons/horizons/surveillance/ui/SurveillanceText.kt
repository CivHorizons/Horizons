package net.civhorizons.horizons.surveillance.ui

import com.hypixel.hytale.server.core.Message
import net.civhorizons.horizons.surveillance.model.LogAction
import net.civhorizons.horizons.surveillance.model.LogDetail
import net.civhorizons.horizons.surveillance.model.LogEntry
import net.civhorizons.horizons.surveillance.model.SurveillanceBlock
import net.civhorizons.horizons.surveillance.model.SurveillanceKind
import net.civhorizons.horizons.surveillance.model.SurveillanceRules.State
import net.civhorizons.horizons.util.translatedText

/**
 * A message from horizons-surveillance.lang. Pass the key without the file prefix.
 */
fun surveillanceTranslation(key: String): Message = Message.translation("horizons-surveillance.$key")

fun SurveillanceKind.displayName(): Message = surveillanceTranslation("kind.${name.lowercase()}")

fun SurveillanceKind.displayText(language: String): String =
    translatedText(language, "horizons-surveillance.kind.${name.lowercase()}")

private const val DAY_MS = 24L * 60 * 60 * 1000

/**
 * A full description of a block's state, for its page.
 */
fun State.describe(block: SurveillanceBlock, now: Long): Message =
    surveillanceTranslation("state.${name.lowercase()}")
        .param("days", ((now - block.lastMemberVisit) / DAY_MS).toString())

fun State.shortName(): Message = surveillanceTranslation("state.short.${name.lowercase()}")

/**
 * What the entry says the player did, without the player: "broke Stone". Its detail is in [language].
 */
fun LogEntry.describe(language: String): Message {
    val key = if (action == LogAction.DEATH && detail != null) "action.deathby" else "action.${action.name.lowercase()}"
    return surveillanceTranslation(key).param("detail", LogDetail.toText(language, detail))
}
