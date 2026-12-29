package net.civhorizons.horizons.aegis.ui

import com.hypixel.hytale.server.core.Message
import net.civhorizons.horizons.aegis.model.AegisKind
import net.civhorizons.horizons.aegis.model.AegisRules.State
import net.civhorizons.horizons.aegis.model.ShownField
import net.civhorizons.horizons.util.translatedText

/**
 * A message from horizons-aegis.lang. Pass the key without the file prefix.
 */
fun aegisTranslation(key: String): Message = Message.translation("horizons-aegis.$key")

fun AegisKind.displayName(): Message = aegisTranslation("kind.${name.lowercase()}")

/**
 * The path of the group a field belongs to, or that it's unknown.
 */
fun ShownField.groupName(): Message = path?.let(Message::raw) ?: aegisTranslation("group.unknown")

/**
 * The kind's name in [language], for UI text, which doesn't fill in a translation passed as a parameter.
 */
fun AegisKind.displayText(language: String): String =
    translatedText(language, "horizons-aegis.kind.${name.lowercase()}")

/**
 * The state's short name in [language], for UI text, which doesn't fill in a translation passed as a parameter.
 */
fun State.shortText(language: String): String =
    translatedText(language, "horizons-aegis.state.short.${name.lowercase()}")
