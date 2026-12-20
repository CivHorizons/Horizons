package net.civhorizons.horizons.aegis

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import net.civhorizons.horizons.aegis.AegisRules.State
import net.civhorizons.horizons.surveillance.translatedText

/**
 * A message from horizons-aegis.lang. Pass the key without the file prefix.
 */
fun aegisTranslation(key: String): Message = Message.translation("horizons-aegis.$key")

fun AegisKind.displayName(): Message = aegisTranslation("kind.${name.lowercase()}")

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

/**
 * An item's name in [language], falling back to its id if the item no longer exists.
 */
fun itemText(language: String, itemId: String): String =
    Item.getAssetMap().getAsset(itemId)?.let { translatedText(language, it.translationKey) } ?: itemId
