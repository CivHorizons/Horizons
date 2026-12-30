package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import net.civhorizons.horizons.moderation.ModerationService
import net.civhorizons.horizons.moderation.ui.ModerationPageEvent.Companion.bind
import java.util.UUID

/**
 * Lists players in PlayersPane.ui: those who are online or banned, or everyone who matches a search.
 */
class PlayersView(
    private val text: ModerationText,
    private val service: ModerationService,
    private val names: PlayerNames,
) {
    /**
     * How asking Hytale for a player who never joined is going.
     */
    enum class Lookup { NONE, RUNNING, FAILED }

    // The selectors of the listed players' rows
    private val rows = mutableMapOf<UUID, String>()

    fun render(
        search: String,
        lookup: Lookup,
        selected: UUID?,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val now = System.currentTimeMillis()
        fun List<Subject>.matching() = filter { search.isEmpty() || it.name?.contains(search, true) == true }
            .sortedWith(compareBy(nullsLast()) { it.name?.lowercase() })

        val bannedIds = service.getBannedPlayers(now)
        val banned = bannedIds.map(names::find).matching()
        val online = names.online().filter { it.id !in bannedIds }.matching()
        val listed = bannedIds + online.map { it.id }
        val offline = if (search.isEmpty()) emptyList() else names.search(search).filter { it.id !in listed }

        commands.clear("#PlayerList")
        rows.clear()
        val list = PlayerList(commands, events)
        list.section("players.online", online) { counts(it.id) }
        list.section("players.banned", banned) { bannedDetail(it.id, now) }
        list.section("players.offline", offline) { counts(it.id) }
        select(selected, commands)

        val found = banned + online + offline
        val canLookUp = search.isNotEmpty() && found.none { it.name.equals(search, ignoreCase = true) }
        renderLookup(commands, list, search, if (canLookUp) lookup else null, found.isEmpty())
    }

    /**
     * Mark the row of [player]. The list stays as it is, so it isn't scrolled back to the top.
     */
    fun select(player: UUID?, commands: UICommandBuilder) {
        rows.forEach { (id, row) -> commands.set("$row #Marker.Visible", id == player) }
    }

    /**
     * @param lookup null if there is nothing to look up
     * @param isNobody whether nobody who has joined matches
     */
    private fun renderLookup(
        commands: UICommandBuilder,
        list: PlayerList,
        search: String,
        lookup: Lookup?,
        isNobody: Boolean,
    ) {
        val name = "name" to search
        val hasFailed = lookup == Lookup.FAILED
        commands.setOptional("#LookupHeadline", if (hasFailed) text.get("players.lookup.failed", name) else null)
        commands.setOptional(
            "#LookupMessage",
            when {
                hasFailed -> text.get("players.lookup.failed.detail")
                lookup == Lookup.RUNNING -> text.get("players.lookup.running", name)
                lookup == Lookup.NONE && isNobody -> text.get("players.none", name)
                else -> null
            },
        )
        when (lookup) {
            Lookup.NONE -> list.row(
                text.get("players.lookup", name), text.get("players.lookup.detail"), LOOK_UP, captures = SEARCHED,
            )
            Lookup.FAILED -> list.row(text.get("players.lookup.again"), null, LOOK_UP, captures = SEARCHED)
            Lookup.RUNNING, null -> Unit
        }
    }

    private fun counts(id: UUID): String? {
        val record = service.getRecord(id)
        val bans = record.bans.size.takeIf { it > 0 }?.let { text.count("bans", it) }
        val warnings = record.warnings.size.takeIf { it > 0 }?.let { text.count("warnings", it) }
        return listOfNotNull(bans, warnings).joinToString().ifEmpty { null }
    }

    private fun bannedDetail(id: UUID, now: Long): String {
        val bans = service.getActiveBans(id, now).joinToString { ban ->
            val scope = "scope" to text.scope(ban.scope)
            if (ban.expiresAt == null) text.get("scope.list.permanent", scope) else {
                text.get("scope.list.until", scope, "date" to text.shortDate(ban.expiresAt, now))
            }
        }
        return if (names.isOnline(id)) "${text.get("players.isonline")}. $bans" else bans
    }

    /**
     * Adds rows to the pane's list.
     */
    private inner class PlayerList(private val commands: UICommandBuilder, private val events: UIEventBuilder) {
        private var size = 0

        /**
         * A header and a row for each player, or nothing if there are none.
         */
        fun section(title: String, players: List<Subject>, detail: (Subject) -> String?) {
            if (players.isEmpty()) return
            header(text.get(title, "count" to players.size))
            players.take(MAX_ROWS).forEach {
                rows[it.id] = row(text.player(it), detail(it), PICK, it.id.toString())
            }
            if (players.size > MAX_ROWS) header(text.get("players.more", "count" to players.size - MAX_ROWS))
        }

        /**
         * @return the selector of the new row
         */
        fun row(
            name: String,
            detail: String?,
            action: String,
            target: String? = null,
            captures: Map<String, String> = emptyMap(),
        ): String {
            val row = "#PlayerList[${size++}]"
            commands.append("#PlayerList", "Pages/Moderation/PickRow.ui")
            commands.set("$row #Name.Text", name)
            commands.setOptional("$row #Detail", detail)
            events.bind(row, action, target, captures)
            return row
        }

        private fun header(title: String) {
            commands.append("#PlayerList", "Pages/Moderation/SectionHeader.ui")
            commands.set("#PlayerList[${size++}].Text", title)
        }
    }

    companion object {
        const val PICK = "Pick"
        const val LOOK_UP = "LookUp"

        private val SEARCHED = mapOf(ModerationPageEvent.VALUE to "#SearchInput.Value")

        // Most rows per section, so a long list doesn't slow down the page
        private const val MAX_ROWS = 50
    }
}
