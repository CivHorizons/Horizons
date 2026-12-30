package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.moderation.model.ModerationResult
import net.civhorizons.horizons.moderation.ui.ModerationPageEvent.Companion.bind
import net.civhorizons.horizons.moderation.ui.PlayersView.Lookup
import java.util.UUID

/**
 * Players on the left, and the picked player's record on the right, where their bans can be lifted.
 */
class ModerationPage(playerRef: PlayerRef, private var selected: Subject? = null, status: String? = null) :
    BaseModerationPage(playerRef, status) {

    private var search = ""
    private var lookup = Lookup.NONE

    // The ban whose card is open to be lifted
    private var lifting: UUID? = null

    private val players = PlayersView(text, service, names)
    private val record = RecordView(text, entries)

    override fun buildPanes(commands: UICommandBuilder, events: UIEventBuilder) {
        commands.set("#SideTitle.Text", text.get("players.title"))
        commands.append("#Side", "Pages/Moderation/PlayersPane.ui")
        commands.set("#SearchInput.PlaceholderText", text.get("players.search"))
        commands.set("#SearchInput.Value", search)
        events.bind(
            "#SearchInput", SEARCH, captures = mapOf(ModerationPageEvent.VALUE to "#SearchInput.Value"),
            type = CustomUIEventBindingType.ValueChanged,
        )

        commands.append("#Main", "Pages/Moderation/RecordPane.ui")
        listOf("#PenalizeButton", "#PenalizeInsteadButton").forEach {
            commands.set("$it.Text", text.get("record.penalize"))
            events.bind(it, PENALIZE)
        }
    }

    override fun render(commands: UICommandBuilder, events: UIEventBuilder) {
        renderPlayers(commands, events)
        renderRecord(commands, events)
    }

    private fun renderPlayers(commands: UICommandBuilder, events: UIEventBuilder) =
        players.render(search, lookup, selected?.id, commands, events)

    private fun renderRecord(commands: UICommandBuilder, events: UIEventBuilder) {
        val subject = selected
        val liftable = subject?.let(::liftableBans).orEmpty()
        // It may have ended or been lifted by someone else since
        if (lifting !in liftable) lifting = null

        val canPenalize = subject != null && mayPenalize(subject)
        commands.set("#PenalizeButton.Visible", canPenalize && lifting == null)
        commands.set("#PenalizeInsteadButton.Visible", canPenalize && lifting != null)
        commands.set("#MainTitle.Text", subject?.let(text::player) ?: text.get("title"))
        commands.clear("#EntryList")
        if (subject == null) {
            commands.setOptional("#Summary", null)
            commands.setOptional("#SummaryDetail", text.get("record.pick"))
        } else {
            val isOnline = names.isOnline(subject.id)
            record.render(
                service.getRecord(subject.id), text.player(subject), isOnline, liftable, lifting, commands, events,
            )
        }
    }

    /**
     * The active bans of [subject] that whoever has the page open may lift.
     */
    private fun liftableBans(subject: Subject): Set<UUID> {
        val rank = rank ?: return emptySet()
        val record = service.getRecord(subject.id)
        val now = System.currentTimeMillis()
        return record.activeBans(now).filter { rank.mayLift(it, record, playerRef.uuid, now) }.map { it.id }.toSet()
    }

    override fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: ModerationPageEvent) {
        when (data.action) {
            SEARCH -> {
                search = data.value.orEmpty().trim().take(MAX_SEARCH)
                lookup = Lookup.NONE
                update(render = ::renderPlayers)
            }
            PlayersView.PICK -> data.targetUuid()?.let {
                select(names.find(it))
                if (lookup == Lookup.RUNNING) {
                    // Its answer would take the place of who was just picked
                    lookup = Lookup.NONE
                    return update()
                }
                update { commands, events ->
                    players.select(it, commands)
                    renderRecord(commands, events)
                }
            }
            PlayersView.LOOK_UP -> {
                // Letters typed while an update was on its way were never sent
                data.value?.let { search = it.trim().take(MAX_SEARCH) }
                lookUp(ref, store)
            }
            PENALIZE -> selected?.let { navigate(ref, store, PenalizePage(playerRef, it)) }
            RecordView.LIFT, RecordView.CANCEL_LIFT -> {
                lifting = data.targetUuid()
                update(render = ::renderRecord)
            }
            RecordView.CONFIRM_LIFT -> lift(data)
        }
    }

    private fun select(subject: Subject) {
        selected = subject
        lifting = null
    }

    private fun lift(data: ModerationPageEvent) {
        val subject = selected ?: return
        val ban = data.targetUuid() ?: return
        val reason = data.value?.trim()?.take(MAX_LIFT_REASON)?.ifEmpty { null }
        lifting = null
        val isActive = service.getActiveBans(subject.id).any { it.id == ban }
        val message = if (isActive && ban !in liftableBans(subject)) text.get("error.lift") else {
            when (val result = service.unban(subject.id, ban, playerRef.uuid, reason)) {
                is ModerationResult.Success -> text.get("lift.done", "name" to text.player(subject))
                is ModerationResult.Error -> errorText(result)
            }
        }
        update(message)
    }

    private fun lookUp(ref: Ref<EntityStore>, store: Store<EntityStore>) {
        val name = search
        if (name.isEmpty() || lookup == Lookup.RUNNING) return
        lookup = Lookup.RUNNING
        update(render = ::renderPlayers)
        val world = store.externalData.world
        names.lookUp(name).whenComplete { found, _ ->
            world.execute {
                val isWaiting = lookup == Lookup.RUNNING && search == name
                if (isWaiting && isOpen(ref) && isAllowed) showLookedUp(found)
            }
        }
    }

    private fun showLookedUp(found: Subject?) {
        lookup = if (found == null) Lookup.FAILED else Lookup.NONE
        if (found == null) {
            update(render = ::renderPlayers)
        } else {
            select(found)
            update()
        }
    }

    private companion object {
        const val SEARCH = "Search"
        const val PENALIZE = "Penalize"

        // As in PlayersPane.ui and RecordRow.ui
        const val MAX_SEARCH = 32
        const val MAX_LIFT_REASON = 500
    }
}
