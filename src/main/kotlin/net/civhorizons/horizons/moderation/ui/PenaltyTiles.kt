package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Penalty
import net.civhorizons.horizons.moderation.model.PlayerRecord
import net.civhorizons.horizons.moderation.ui.ModerationPageEvent.Companion.bind

/**
 * Shows the choices of a [PenaltyForm] in PenalizePane.ui.
 */
class PenaltyTiles(
    private val text: ModerationText,
    private val commands: UICommandBuilder,
    private val events: UIEventBuilder,
) {
    private class Tile(val name: String, val detail: String?, val target: String, val isPicked: Boolean)

    fun render(form: PenaltyForm, record: PlayerRecord) {
        show("#PenaltyTiles", PENALTY, if (form.offense == null) customTiles(form) else standardTiles(form, record))

        val hasLength = form.isCustomBan == true
        commands.set("#Length.Visible", hasLength)
        commands.set("#Days.Visible", form.needsDays)
        if (hasLength) {
            val lengths = PenaltyForm.Length.entries.map {
                val name = it.penalty?.let(text::penalty) ?: text.get("penalize.other")
                Tile(name, null, it.name, it == form.length)
            }
            show("#LengthTiles", LENGTH, lengths, perRow = lengths.size)
        }

        val onlyScope = form.scopes.singleOrNull()
        commands.set("#Scope.Visible", form.isBan)
        commands.setOptional("#ScopeText", onlyScope?.let(text::scope))
        val scopes = if (onlyScope != null) emptyList() else form.scopes.map {
            Tile(text.scope(it), null, it.name, it == form.scope)
        }
        show("#ScopeTiles", SCOPE, scopes)
    }

    private fun customTiles(form: PenaltyForm) = listOf(
        Tile(text.get("entry.warning"), null, WARNING, form.isCustomBan == false),
        Tile(text.get("penalize.ban"), null, BAN, form.isCustomBan == true),
    )

    private fun standardTiles(form: PenaltyForm, record: PlayerRecord): List<Tile> {
        val offense = form.offense ?: return emptyList()
        val earlier = record.entries().filter { it.offense == offense.id }
        return offense.penalties.mapIndexed { index, penalty ->
            val last = earlier.firstOrNull { it.penalty == penalty }
            val detail = if (last == null) text.get("penalize.notgiven") else {
                text.get("penalize.given", "date" to text.date(last.createdAt))
            }
            Tile(text.penalty(penalty), detail, index.toString(), penalty == form.penalty)
        }
    }

    private fun show(selector: String, action: String, tiles: List<Tile>, perRow: Int = PER_ROW) {
        commands.clear(selector)
        tiles.chunked(perRow).forEachIndexed { rowIndex, row ->
            commands.append(selector, "Pages/Moderation/TileRow.ui")
            row.forEachIndexed { index, tile ->
                commands.append("$selector[$rowIndex]", "Pages/Moderation/Tile.ui")
                val tileSelector = "$selector[$rowIndex][$index]"
                commands.set("$tileSelector #Name.Text", tile.name)
                commands.setOptional("$tileSelector #Detail", tile.detail)
                commands.set("$tileSelector #Marker.Visible", tile.isPicked)
                events.bind("$tileSelector #Button", action, tile.target)
            }
        }
    }

    companion object {
        private const val PENALTY = "Penalty"
        private const val LENGTH = "Length"
        private const val SCOPE = "Scope"
        private const val WARNING = "Warning"
        private const val BAN = "Ban"

        private const val PER_ROW = 4

        /**
         * Pick the tile that was clicked in [form].
         */
        fun pick(form: PenaltyForm, data: ModerationPageEvent) {
            val target = data.target ?: return
            when (data.action) {
                PENALTY -> if (form.offense == null) {
                    form.pickCustom(isBan = target == BAN)
                } else {
                    target.toIntOrNull()?.let(form::pickStandard)
                }
                LENGTH -> PenaltyForm.Length.entries.find { it.name == target }?.let(form::pickLength)
                SCOPE -> BanScope.entries.find { it.name == target }?.let(form::pickScope)
            }
        }
    }
}
