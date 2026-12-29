package net.civhorizons.horizons.surveillance.ui

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import net.civhorizons.horizons.surveillance.model.LogAction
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
 * Log details are stored as text. Something with a translation, like an item or a creature's name, is stored as its
 * translation key behind [TRANSLATED]; anything else as plain text.
 */
object LogDetail {
    private const val TRANSLATED = "#"

    /**
     * Store a name shown to players.
     */
    fun of(message: Message?): String? =
        message?.messageId?.let { TRANSLATED + it } ?: message?.rawText

    /**
     * Store a block type, as its item's name.
     */
    fun ofBlock(blockId: String?): String? {
        if (blockId == null) return null
        val item = BlockType.getAssetMap().getAsset(blockId)?.item ?: Item.getAssetMap().getAsset(blockId)
        return item?.translationKey?.let { TRANSLATED + it } ?: blockId
    }

    fun toText(language: String, detail: String?): String = when {
        detail == null -> translatedText(language, "horizons-surveillance.action.someone")
        detail.startsWith(TRANSLATED) -> translatedText(language, detail.removePrefix(TRANSLATED))
        else -> detail
    }
}

/**
 * What the entry says the player did, without the player: "broke Stone". Its detail is in [language].
 */
fun LogEntry.describe(language: String): Message {
    val key = if (action == LogAction.DEATH && detail != null) "action.deathby" else "action.${action.name.lowercase()}"
    return surveillanceTranslation(key).param("detail", LogDetail.toText(language, detail))
}
