package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.PlayerRecord
import net.civhorizons.horizons.moderation.model.RecordEntry
import net.civhorizons.horizons.moderation.model.Warning
import net.civhorizons.horizons.moderation.ui.ModerationPageEvent.Companion.bind
import java.util.UUID

/**
 * Shows a player's record in RecordPane.ui: active bans first, then everything else from newest to oldest.
 */
class RecordView(private val text: ModerationText, private val entries: EntryText) {

    /**
     * @param name what to call the player
     * @param liftable the active bans that can be lifted from here
     * @param lifting the active ban whose card is open to be lifted, if any
     */
    @Suppress("LongParameterList")
    fun render(
        record: PlayerRecord,
        name: String,
        isOnline: Boolean,
        liftable: Set<UUID>,
        lifting: UUID?,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val now = System.currentTimeMillis()
        val active = record.activeBans(now)
        renderSummary(record, active, isOnline, commands)

        val list = EntryList(commands, now)
        if (active.isNotEmpty()) list.header("record.now")
        active.forEach { ban ->
            val row = list.entry(ban)
            if (ban.id == lifting) {
                renderLift(row, ban, record, name, now, commands, events)
            } else if (ban.id in liftable) {
                commands.set("$row #LiftButton.Visible", true)
                commands.set("$row #LiftButton.Text", text.get("lift.button"))
                events.bind("$row #LiftButton", LIFT, ban.id.toString())
            }
        }
        val earlier = record.entries() - active.toSet()
        if (earlier.isNotEmpty()) list.header("record.earlier")
        earlier.forEach { list.entry(it) }
    }

    private fun renderSummary(
        record: PlayerRecord,
        active: List<Ban>,
        isOnline: Boolean,
        commands: UICommandBuilder,
    ) {
        val scope = BanScope.of(active.any { it.scope.coversGame }, active.any { it.scope.coversDiscord })
        commands.setOptional(
            "#Summary",
            if (scope == null) text.get("record.notbanned") else {
                text.get("record.banned", "scope" to text.scopeText(scope))
            },
        )
        val presence = text.get(if (isOnline) "record.online" else "record.offline")
        val total = if (record.bans.isEmpty() && record.warnings.isEmpty()) {
            text.get("record.nothing")
        } else {
            text.get(
                "record.counts",
                "bans" to text.count("bans", record.bans.size),
                "warnings" to text.count("warnings", record.warnings.size),
            )
        }
        commands.setOptional("#SummaryDetail", "$presence $total")
    }

    @Suppress("LongParameterList")
    private fun renderLift(
        row: String,
        ban: Ban,
        record: PlayerRecord,
        name: String,
        now: Long,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val remaining = record.activeBans(now).filter { it.id != ban.id }
        commands.set("$row #Lift.Visible", true)
        commands.set("$row #LiftReasonHeader.Text", text.get("lift.reason"))
        commands.set("$row #LiftOptional.Text", text.get("lift.optional"))
        commands.set("$row #LiftHeadline.Text", regained(ban, remaining, name))
        commands.setOptional("$row #LiftRemaining", remaining.joinToString(" ", transform = ::stillBanned))
        // Those that would have run out by now make no difference
        val replaced = record.replacedWhenGiven(ban).mapNotNull { old -> old.expiresAt?.let { old to it } }
            .filter { (_, end) -> end > now }
            .joinToString(" ") { (old, end) ->
                text.get("lift.replaced", "penalty" to text.given(old.penalty), "date" to text.date(end))
            }
        commands.setOptional("$row #LiftReplaced", replaced)

        commands.set("$row #LiftConfirmButton.Text", text.get("lift.button"))
        events.bind(
            "$row #LiftConfirmButton", CONFIRM_LIFT, ban.id.toString(),
            mapOf(ModerationPageEvent.VALUE to "$row #LiftReason.Value"),
        )
        commands.set("$row #LiftCancelButton.Text", text.get("lift.cancel"))
        events.bind("$row #LiftCancelButton", CANCEL_LIFT)
    }

    /**
     * What the player can do again once [ban] is lifted and only [remaining] are left.
     */
    private fun regained(ban: Ban, remaining: List<Ban>, name: String): String {
        val game = ban.scope.coversGame && remaining.none { it.scope.coversGame }
        val discord = ban.scope.coversDiscord && remaining.none { it.scope.coversDiscord }
        val regained = BanScope.of(game, discord)
        return if (regained == null) {
            text.get("lift.still", "name" to name, "scope" to text.scopeText(ban.scope))
        } else {
            text.get("lift.back.${regained.name.lowercase()}", "name" to name)
        }
    }

    private fun stillBanned(ban: Ban): String {
        val scope = "scope" to text.scopeText(ban.scope)
        return if (ban.expiresAt == null) {
            text.get("lift.remaining.permanent", scope)
        } else {
            text.get("lift.remaining", scope, "date" to text.date(ban.expiresAt))
        }
    }

    /**
     * Adds rows to the pane's list.
     */
    private inner class EntryList(private val commands: UICommandBuilder, private val now: Long) {
        private var size = 0

        fun header(key: String) {
            commands.append(LIST, "Pages/Moderation/SectionHeader.ui")
            commands.set("$LIST[${size++}].Text", text.get(key))
        }

        /**
         * @return the selector of the new row
         */
        fun entry(entry: RecordEntry): String {
            val row = "$LIST[${size++}]"
            commands.append(LIST, "Pages/Moderation/RecordRow.ui")
            entries.set(commands, row, entry, now)
            commands.set("$row #LiftButton.Visible", false)
            commands.set("$row #Offense.Text", entries.offense(entry))
            commands.setOptional("$row #Notes", entry.notes?.let { text.get("entry.notes", "notes" to it) })
            commands.set("$row #Given.Text", given(entry))
            val ban = entry as? Ban
            commands.setOptional("$row #Lifted", ban?.lift?.let { lift ->
                val date = "date" to text.date(lift.at)
                val staff = "staff" to entries.staff(lift.by)
                if (lift.reason == null) text.get("entry.lift", date, staff) else {
                    text.get("entry.lift.reason", date, staff, "reason" to lift.reason)
                }
            })
            commands.setOptional("$row #Confirmed", (entry as? Warning)?.let(::confirmed))
            val needsDiscord = ban != null && ban.isActive(now) && ban.scope.coversDiscord
            commands.setOptional("$row #DiscordNote", if (needsDiscord) text.get("entry.discord") else null)
            return row
        }

        private fun confirmed(warning: Warning): String =
            warning.confirmedAt?.let { text.get("entry.confirmed", "date" to text.date(it)) }
                ?: text.get("entry.unconfirmed")

        private fun given(entry: RecordEntry): String {
            val date = "date" to text.date(entry.createdAt)
            val staff = "staff" to entries.staff(entry.issuer)
            val end = (entry as? Ban)?.takeIf { it.lift == null }?.expiresAt
                ?: return text.get("entry.given", date, staff)
            return if (end > now) {
                text.get("entry.given.ends", date, staff, "end" to text.date(end), "left" to text.left(end, now))
            } else {
                text.get("entry.given.ended", date, staff, "end" to text.date(end))
            }
        }
    }

    companion object {
        const val LIFT = "Lift"
        const val CONFIRM_LIFT = "ConfirmLift"
        const val CANCEL_LIFT = "CancelLift"

        private const val LIST = "#EntryList"
    }
}
