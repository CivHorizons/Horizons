package net.civhorizons.horizons.moderation.ui

import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Penalty
import net.civhorizons.horizons.moderation.model.PlayerRecord

/**
 * What giving a penalty would do, as told before it's given.
 *
 * @param isPossible whether it can be given
 */
data class Outcome(val headline: String, val detail: String?, val note: String?, val isPossible: Boolean) {

    companion object {
        /**
         * What the penalty in [form] would do to a player called [name], or what is still to be picked.
         *
         * @param mayLift whether whoever gives a ban that replaces these could lift it again
         */
        @Suppress("LongParameterList")
        fun of(
            form: PenaltyForm?,
            record: PlayerRecord,
            isOnline: Boolean,
            name: String,
            text: ModerationText,
            now: Long = System.currentTimeMillis(),
            mayLift: (replaced: List<Ban>, now: Long) -> Boolean,
        ): Outcome {
            val scope = form?.scope
            val penalty = form?.penalty
            return when {
                form == null || (penalty == null && !form.isBan) -> unfinished("outcome.pick", text)
                penalty == Penalty.Warning -> {
                    val detail = if (isOnline) "outcome.warning.online" else "outcome.warning.offline"
                    Outcome(text.get("outcome.warning"), text.get(detail, "name" to name), null, true)
                }
                penalty == null && !form.needsDays -> unfinished("outcome.pick.length", text)
                scope == null -> unfinished("outcome.pick.scope", text)
                else -> ofBan(penalty, scope, record, isOnline, name, text, now, mayLift)
            }
        }

        /**
         * For a penalty that only admins may give.
         */
        fun adminsOnly(text: ModerationText) =
            Outcome(text.get("outcome.adminsonly"), text.get("outcome.adminsonly.detail"), null, false)

        private fun unfinished(key: String, text: ModerationText) = Outcome(text.get(key), null, null, false)

        /**
         * @param penalty null if its length isn't known yet
         */
        @Suppress("LongParameterList")
        private fun ofBan(
            penalty: Penalty?,
            scope: BanScope,
            record: PlayerRecord,
            isOnline: Boolean,
            name: String,
            text: ModerationText,
            now: Long,
            mayLift: (replaced: List<Ban>, now: Long) -> Boolean,
        ): Outcome {
            val expiresAt = penalty?.expiresAt(now)
            val replaced = if (penalty == null) emptyList() else record.replacedBy(scope, expiresAt, now)
            if (replaced == null) {
                val detail = text.get("outcome.nothing.detail", "name" to name)
                return Outcome(text.get("outcome.nothing"), detail, null, false)
            }
            val headline = when {
                penalty == null -> "outcome.other"
                expiresAt == null -> "outcome.permanent"
                else -> "outcome.until"
            }
            val detail = listOfNotNull(
                replaces(replaced, text),
                if (isOnline && scope.coversGame) text.get("outcome.kick", "name" to name) else null,
            )
            val notes = listOfNotNull(
                if (mayLift(replaced, now)) null else text.get("outcome.cantlift"),
                if (scope.coversDiscord) text.get("outcome.discord") else null,
            )
            return Outcome(
                text.get(headline, "scope" to text.scopeText(scope), "date" to text.date(expiresAt ?: now)),
                detail.joinToString(" "),
                notes.joinToString(" ").ifEmpty { null },
                true,
            )
        }

        private fun replaces(bans: List<Ban>, text: ModerationText): String? {
            if (bans.isEmpty()) return null
            val ends = bans.mapNotNull { it.expiresAt }.sorted().joinToString { text.date(it) }
            val key = if (bans.size == 1) "outcome.replaces.one" else "outcome.replaces.many"
            return text.get(key, "count" to bans.size, "end" to ends)
        }
    }
}
