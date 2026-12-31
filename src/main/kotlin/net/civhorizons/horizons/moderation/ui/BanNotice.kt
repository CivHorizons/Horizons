package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.server.core.Message
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.Offense

/**
 * What a banned player is shown when they're removed or refused: why, until when, and how to appeal.
 *
 * It's filled in here and always in one language. A player who is still connecting doesn't have Horizons' translations,
 * and Hytale doesn't say which language they use.
 *
 * @param offenses the standard offenses, by id
 * @param appealUrl where to appeal, or blank to leave that out
 */
class BanNotice(
    private val text: ModerationText,
    private val offenses: Map<String, Offense>,
    private val appealUrl: String,
) {

    fun message(ban: Ban, now: Long = System.currentTimeMillis()): Message {
        var reason = ban.reason
        var message = build(ban, reason, now)
        // Letters can take several bytes each, so this depends on what was written
        while (message.formattedMessage.computeSize() > MAX_BYTES && reason.length > 1) {
            reason = reason.take(reason.length - SHORTEN_BY.coerceAtMost(reason.length - 1))
            message = build(ban, "$reason$ELLIPSIS", now)
        }
        return message
    }

    private fun build(ban: Ban, reason: String, now: Long): Message {
        val until = if (ban.expiresAt == null) text.get("notice.permanent") else {
            text.get("notice.until", "date" to text.dateTime(ban.expiresAt), "left" to text.left(ban.expiresAt, now))
        }
        val offense = ban.offense?.let { offenses[it]?.name ?: it }
        val why = if (offense == null) text.get("notice.reason", "reason" to reason) else {
            text.get("notice.reason.offense", "offense" to offense, "reason" to reason)
        }
        val message = Message.raw("$until\n${wrap(why)}")
        if (appealUrl.isBlank()) return message
        // Written out, so it can also be typed over
        val address = appealUrl.substringAfter("://")
        val appeal = Message.raw("\n${text.get("notice.appeal")} ")
        return Message.join(message, appeal, Message.raw(address).link(appealUrl))
    }

    companion object {
        /**
         * How long a reason can be to be shown in full, beside the name of any standard offense.
         */
        const val MAX_REASON = 180

        /**
         * Hytale drops the whole message if it's larger.
         */
        const val MAX_BYTES = 1000

        // The disconnect screen doesn't wrap text, and more than four lines in all push its buttons off the screen
        private const val MAX_LINE = 130
        private const val MAX_LINES = 2
        private const val SHORTEN_BY = 10
        private const val ELLIPSIS = "\u2026"

        /**
         * [text] broken into lines that fit the disconnect screen, and cut short if there are too many.
         */
        fun wrap(text: String): String {
            val lines = mutableListOf("")
            text.split(Regex("""\s+""")).flatMap { it.chunked(MAX_LINE) }.forEach { word ->
                val longer = "${lines.last()} $word".trimStart()
                if (longer.length <= MAX_LINE) lines[lines.lastIndex] = longer else lines += word
            }
            if (lines.size <= MAX_LINES) return lines.joinToString("\n")
            return lines.take(MAX_LINES).joinToString("\n").dropLast(1) + ELLIPSIS
        }
    }
}
