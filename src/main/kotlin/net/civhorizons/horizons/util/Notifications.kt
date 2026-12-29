package net.civhorizons.horizons.util

import com.hypixel.hytale.protocol.SoundCategory
import com.hypixel.hytale.protocol.packets.interface_.NotificationStyle
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.SoundUtil
import com.hypixel.hytale.server.core.util.NotificationUtil
import java.util.Collections
import java.util.WeakHashMap

private val repeats = RepeatLimit<PlayerRef, Any>()

private val refusedSound = WorldSound("SFX_Generic_Crafting_Failed")

/**
 * Show the player a short notification about something they did or that just happened to them. The same one again
 * within a second isn't sent, since holding a button can repeat it many times over.
 *
 * @param tag a notification replaces the one still on screen with the same tag. By default, that is one with the same
 * translation.
 * @return whether it was sent
 */
fun PlayerRef.notify(
    message: Message,
    style: NotificationStyle = NotificationStyle.Default,
    tag: String? = message.messageId,
): Boolean {
    if (!repeats.allows(this, message.formattedMessage)) return false
    NotificationUtil.sendNotification(packetHandler, message, null, null, null, style, tag)
    return true
}

/**
 * Show the player why something they tried didn't happen, with a sound so they don't miss it.
 *
 * @param playSound what to play instead of the usual sound
 */
fun PlayerRef.notifyRefusal(message: Message, playSound: () -> Unit = { playRefused() }) {
    if (notify(message, NotificationStyle.Danger)) playSound()
}

private fun PlayerRef.playRefused() {
    refusedSound.index()?.let { SoundUtil.playSoundEvent2dToPlayer(this, it, SoundCategory.UI) }
}

/**
 * Holds back a repeat of the last thing sent to someone, until [intervalNanos] after it was last let through.
 * Safe to use from any thread.
 */
internal class RepeatLimit<K : Any, V : Any>(
    private val intervalNanos: Long = 1_000_000_000,
    private val now: () -> Long = System::nanoTime,
) {
    private class Sent(val value: Any, val at: Long)

    // Weak, so players who left are forgotten
    private val last = Collections.synchronizedMap(WeakHashMap<K, Sent>())

    fun allows(receiver: K, value: V): Boolean = synchronized(last) {
        val time = now()
        val isRepeat = last[receiver]?.let { it.value == value && time - it.at < intervalNanos } ?: false
        if (!isRepeat) last[receiver] = Sent(value, time)
        !isRepeat
    }
}
