package net.civhorizons.horizons.util

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import com.hypixel.hytale.server.core.modules.i18n.I18nModule

/**
 * The text of translation [key] in [language]. UI text doesn't fill in a translation passed as a parameter, so it gets
 * this text instead.
 */
fun translatedText(language: String, key: String): String = I18nModule.get().getMessage(language, key) ?: key

/**
 * An item's display name, falling back to its id if the item no longer exists.
 */
fun itemName(itemId: String): Message =
    Item.getAssetMap().getAsset(itemId)?.let { Message.translation(it.translationKey) } ?: Message.raw(itemId)

/**
 * An item's name in [language], falling back to its id if the item no longer exists.
 */
fun itemText(language: String, itemId: String): String =
    Item.getAssetMap().getAsset(itemId)?.let { translatedText(language, it.translationKey) } ?: itemId
