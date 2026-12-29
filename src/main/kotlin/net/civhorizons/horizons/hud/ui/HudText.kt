package net.civhorizons.horizons.hud.ui

import com.hypixel.hytale.server.core.Message

/**
 * A message from horizons-hud.lang. Pass the key without the file prefix.
 */
fun hudTranslation(key: String): Message = Message.translation("horizons-hud.$key")

/**
 * A group's [path], cut to fit the HUD. The end tells subgroups apart, so that is the part to keep.
 */
internal fun shortenPath(path: String) = if (path.length <= MAX_PATH) path else "…" + path.takeLast(MAX_PATH - 1)

const val GROUP_COLOR = "#8cc8ff"
const val RED = "#ff6b6b"

private const val MAX_PATH = 40
