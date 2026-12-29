package net.civhorizons.horizons.surveillance.model

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import net.civhorizons.horizons.util.translatedText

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
