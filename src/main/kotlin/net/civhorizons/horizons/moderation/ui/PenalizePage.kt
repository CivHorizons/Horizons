package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.ModerationResult
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Penalty
import net.civhorizons.horizons.moderation.model.RecordEntry
import net.civhorizons.horizons.moderation.ui.ModerationPageEvent.Companion.bind

/**
 * Warns or bans [subject]: offenses on the left, and the penalty for the picked one on the right.
 */
class PenalizePage(playerRef: PlayerRef, private val subject: Subject) : BaseModerationPage(playerRef) {

    private val offenses: List<Offense> = service.offenses.values.toList()
    private val name = text.player(subject)

    // Null until an offense, or Custom, is picked
    private var form: PenaltyForm? = null

    override fun buildPanes(commands: UICommandBuilder, events: UIEventBuilder) {
        commands.set("#SideTitle.Text", text.get("penalize.offenses"))
        commands.append("#Side", "Pages/Moderation/OffensesPane.ui")
        val record = service.getRecord(subject.id).entries()
        offenses.forEachIndexed { index, offense ->
            commands.append("#OffenseList", ROW)
            val steps = offense.penalties.map(text::penalty)
                .mapIndexed { step, penalty -> if (step == 0) penalty else penalty.replaceFirstChar(Char::lowercase) }
            commands.set("#OffenseList[$index] #Name.Text", offense.name)
            commands.set("#OffenseList[$index] #Detail.Text", steps.joinToString())
            val earlier = record.count { it.offense == offense.id }
            commands.setOptional(
                "#OffenseList[$index] #Count",
                if (earlier > 0) text.get("penalize.earlier", "count" to earlier) else null,
            )
            events.bind("#OffenseList[$index]", OFFENSE, offense.id)
        }
        commands.append("#CustomOffense", ROW)
        commands.set("$CUSTOM_ROW #Name.Text", text.get("penalize.custom"))
        commands.set("$CUSTOM_ROW #Detail.Text", text.get("penalize.custom.detail"))
        events.bind(CUSTOM_ROW, CUSTOM)

        commands.set("#MainTitle.Text", text.get("penalize.title", "name" to name))
        commands.append("#Main", "Pages/Moderation/PenalizePane.ui")
        for ((label, key) in LABELS) commands.set("$label.Text", text.get(key, "name" to name))
        commands.set("#NotesInput.PlaceholderText", text.get("penalize.notes.placeholder"))
        events.bind("#SubmitButton", SUBMIT, captures = FIELDS)
        events.bind("#CancelButton", CANCEL)
    }

    override fun render(commands: UICommandBuilder, events: UIEventBuilder) {
        val form = form
        offenses.forEachIndexed { index, offense ->
            commands.set("#OffenseList[$index] #Marker.Visible", form?.offense == offense)
        }
        commands.set("#CustomOffense.Visible", rank?.mayGive(offense = null, penalty = null) == true)
        commands.set("$CUSTOM_ROW #Marker.Visible", form != null && form.offense == null)
        commands.set("#Hint.Visible", form == null)
        commands.set("#Form.Visible", form != null)
        if (form != null) {
            renderCases(form, commands)
            PenaltyTiles(text, commands, events).render(form, service.getRecord(subject.id))
        }
        renderOutcome(form, commands)
    }

    private fun renderCases(form: PenaltyForm, commands: UICommandBuilder) {
        val cases = service.getRecord(subject.id).entries()
            .filter { form.offense == null || it.offense == form.offense.id }
        commands.set(
            "#CasesHeader.Text",
            text.get(if (form.offense == null) "penalize.cases.all" else "penalize.cases"),
        )
        commands.clear("#CaseList")
        cases.forEachIndexed { index, entry -> renderCase(form, entry, "#CaseList[$index]", commands) }
        if (cases.isEmpty()) {
            commands.append("#CaseList", "Pages/Moderation/NoCases.ui")
            commands.set("#CaseList[0].Text", text.get("penalize.cases.none"))
        }
    }

    private fun renderCase(form: PenaltyForm, entry: RecordEntry, row: String, commands: UICommandBuilder) {
        commands.append("#CaseList", "Pages/Moderation/CaseRow.ui")
        entries.set(commands, row, entry, System.currentTimeMillis())
        val by = text.get("entry.brief", "date" to text.date(entry.createdAt), "staff" to entries.staff(entry.issuer))
        commands.set("$row #Given.Text", by)
        commands.setOptional("$row #Offense", if (form.offense == null) entries.offense(entry) else null)
    }

    private fun renderOutcome(form: PenaltyForm?, commands: UICommandBuilder) {
        val rank = rank
        val outcome = if (form != null && rank?.mayGive(form.offense, form.penalty) != true) {
            Outcome.adminsOnly(text)
        } else {
            val record = service.getRecord(subject.id)
            Outcome.of(form, record, names.isOnline(subject.id), name, text) { replaced, now ->
                rank?.mayLiftAfterReplacing(replaced, record, playerRef.uuid, now) == true
            }
        }
        commands.set("#OutcomeHeadline.Text", outcome.headline)
        commands.setOptional("#OutcomeDetail", outcome.detail)
        commands.setOptional("#OutcomeNote", outcome.note)
        commands.set("#SubmitButton.Disabled", !outcome.isPossible)
        commands.set("#SubmitButton.Text", submitText(form))
        // The reason for a ban that only covers Discord doesn't reach the player yet (#99)
        val isTold = form?.penalty == Penalty.Warning || form?.isShownAtLogin == true
        commands.set(
            "#ReasonHeader.Text",
            text.get(if (isTold) "penalize.reason.told" else "penalize.reason", "name" to name),
        )
        commands.set(
            "#ReasonRequired.Text",
            if (form?.isShownAtLogin != true) text.get("penalize.required") else {
                text.get("penalize.required.max", "max" to BanNotice.MAX_REASON)
            },
        )
    }

    private fun submitText(form: PenaltyForm?): String = when (val penalty = form?.penalty) {
        Penalty.Warning -> text.get("penalize.submit.warning")
        Penalty.PermanentBan -> text.get("penalize.submit.permanent")
        is Penalty.TemporaryBan -> text.get("penalize.submit.length", "length" to text.length(penalty.length))
        null -> text.get(if (form?.needsDays == true) "penalize.submit.other" else "penalize.submit")
    }

    override fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: ModerationPageEvent) {
        when (data.action) {
            SUBMIT -> submit(ref, store, data)
            CANCEL -> navigate(ref, store, ModerationPage(playerRef, subject))
            else -> {
                pick(data)
                update()
            }
        }
    }

    private fun pick(data: ModerationPageEvent) {
        when (data.action) {
            OFFENSE -> service.offenses[data.target]?.let { form = PenaltyForm(it) }
            CUSTOM -> form = PenaltyForm(null)
            else -> form?.let { PenaltyTiles.pick(it, data) }
        }
    }

    private fun submit(ref: Ref<EntityStore>, store: Store<EntityStore>, data: ModerationPageEvent) {
        val form = form ?: return
        val penalty = form.penalty(data.days)
        val reason = data.reason.orEmpty().trim().take(MAX_REASON)
        val problem = when {
            subject.id == playerRef.uuid -> "error.self"
            !mayPenalize(subject) -> "error.staff"
            rank?.mayGive(form.offense, penalty) != true -> "outcome.adminsonly"
            form.isShownAtLogin && reason.length > BanNotice.MAX_REASON -> "error.longreason"
            else -> form.problem(penalty)
        }
        if (penalty == null || problem != null) {
            return update(problem?.let { text.get(it, "count" to reason.length, "max" to BanNotice.MAX_REASON) })
        }

        val notes = data.notes?.trim()?.take(MAX_NOTES)?.ifEmpty { null }
        when (val result = give(form, penalty, reason, notes)) {
            is ModerationResult.Error -> update(errorText(result))
            is ModerationResult.Success ->
                navigate(ref, store, ModerationPage(playerRef, subject, doneText(penalty, form.scope)))
        }
    }

    private fun give(
        form: PenaltyForm,
        penalty: Penalty,
        reason: String,
        notes: String?,
    ): ModerationResult<RecordEntry> {
        val staff = playerRef.uuid
        val scope = form.scope
        val offense = form.offense
        return when {
            offense != null -> service.penalize(subject.id, subject.name, offense, penalty, reason, staff, notes, scope)
            penalty == Penalty.Warning || scope == null -> service.warn(subject.id, subject.name, reason, staff, notes)
            else -> {
                val now = System.currentTimeMillis()
                service.ban(
                    subject.id, subject.name, scope, reason, staff, penalty.expiresAt(now), notes, now = now,
                )
            }
        }
    }

    private fun doneText(penalty: Penalty, scope: BanScope?): String =
        if (penalty == Penalty.Warning || scope == null) {
            text.get("done.warning", "name" to name)
        } else {
            text.get("done.ban", "name" to name, "scope" to text.scopeText(scope))
        }

    private companion object {
        const val OFFENSE = "Offense"
        const val CUSTOM = "Custom"
        const val SUBMIT = "Submit"
        const val CANCEL = "Cancel"

        const val ROW = "Pages/Moderation/PickRow.ui"
        const val CUSTOM_ROW = "#CustomOffense[0]"

        // As in PenalizePane.ui
        const val MAX_REASON = 500
        const val MAX_NOTES = 1000

        val FIELDS = mapOf(
            ModerationPageEvent.REASON to "#ReasonInput.Value",
            ModerationPageEvent.NOTES to "#NotesInput.Value",
            ModerationPageEvent.DAYS to "#DaysInput.Value",
        )

        /**
         * The labels that always say the same, with their translations.
         */
        val LABELS = mapOf(
            "#Hint" to "penalize.hint",
            "#PenaltyHeader" to "penalize.penalty",
            "#LengthHeader" to "penalize.length",
            "#DaysLabel" to "penalize.days",
            "#ScopeHeader" to "penalize.scope",
            "#NotesHeader" to "penalize.notes",
            "#NotesOptional" to "penalize.optional",
            "#OutcomeHeader" to "penalize.outcome",
            "#CancelButton" to "penalize.cancel",
        )
    }
}
