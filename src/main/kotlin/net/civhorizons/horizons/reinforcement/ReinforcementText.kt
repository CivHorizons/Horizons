package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.asset.type.item.config.Item

/**
 * A message from horizons-reinforcement.lang. Pass the key without the file prefix.
 */
fun reinforcementTranslation(key: String): Message = Message.translation("horizons-reinforcement.$key")

/**
 * An item's display name, falling back to its id if the item no longer exists.
 */
fun itemName(itemId: String): Message =
    Item.getAssetMap().getAsset(itemId)?.let { Message.translation(it.translationKey) } ?: Message.raw(itemId)
