package net.civhorizons.horizons.surveillance.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.menu.ui.BaseMenuPage
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindValueChanged
import net.civhorizons.horizons.surveillance.ListedBlock
import net.civhorizons.horizons.surveillance.SurveillanceModule
import net.civhorizons.horizons.surveillance.SurveillanceRules
import net.civhorizons.horizons.surveillance.SurveillanceService
import net.civhorizons.horizons.surveillance.displayText
import net.civhorizons.horizons.surveillance.shortName
import net.civhorizons.horizons.surveillance.surveillanceTranslation
import java.util.UUID

/**
 * The Surveillance tab: which groups' alerts the player hears, and every Sentry and Sentinel of their groups.
 *
 * Blocks are listed for groups where the player can read logs or manage them, loaded or not.
 */
class SurveillanceTabPage(playerRef: PlayerRef, status: Message? = null) :
    BaseMenuPage(playerRef, SurveillanceModule.MENU_TAB, status) {

    private val service: SurveillanceService get() = Horizons.instance.surveillanceModule.service

    private var search = ""

    // Null until loaded
    private var blocks: List<ListedBlock>? = null
    private var blocksFailed = false
    private var blocksRequested = false

    override fun buildPage(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendBody(commands, BODY)
        commands.set("#Heading.Text", surveillanceTranslation("tab.heading"))
        commands.set("#Intro.Text", surveillanceTranslation("tab.intro"))
        buildAlerts(commands, events)

        commands.set("#BlocksHeader.Text", surveillanceTranslation("tab.blocks"))
        commands.set("#SearchInput.PlaceholderText", surveillanceTranslation("tab.search"))
        commands.set("#SearchInput.Value", search)
        events.bindValueChanged("#SearchInput", SEARCH, capture = "#SearchInput.Value")
        buildBlockList(commands)
        requestBlocks(store)
    }

    private fun buildAlerts(commands: UICommandBuilder, events: UIEventBuilder) {
        val groups = alertGroups()
        commands.set("#AlertsHeader.Text", surveillanceTranslation("tab.alerts"))
        commands.set("#NoAlertsLabel.Text", surveillanceTranslation("tab.alerts.none"))
        commands.set("#NoAlertsLabel.Visible", groups.isEmpty())
        groups.forEachIndexed { i, group ->
            val row = "#AlertList[$i]"
            commands.append("#AlertList", ALERT_ROW)
            commands.set("$row #Name.Text", group.path)
            commands.set("$row #CheckBox.Value", !service.isMuted(playerRef.uuid, group.uuid))
            events.bindValueChanged("$row #CheckBox", TOGGLE_ALERTS, group.uuid.toString())
        }
    }

    private fun buildBlockList(commands: UICommandBuilder) {
        commands.clear("#BlockList")
        val listed = blocks
        val groups = readableGroups().associateBy { it.uuid }
        val query = search.trim().lowercase()
        val shown = listed.orEmpty().filter { entry ->
            val group = groups[entry.block.group] ?: return@filter false
            query.isEmpty() || entry.block.name.lowercase().contains(query) || group.path.lowercase().contains(query)
        }
        val message = when {
            blocksFailed -> surveillanceTranslation("tab.blocks.failed")
            listed == null -> surveillanceTranslation("tab.blocks.loading")
            shown.isEmpty() -> surveillanceTranslation("tab.blocks.empty")
            else -> null
        }
        commands.set("#BlockMessage.Visible", message != null)
        if (message != null) commands.set("#BlockMessage.Text", message)

        val now = System.currentTimeMillis()
        shown.forEachIndexed { i, entry ->
            val row = "#BlockList[$i]"
            val block = entry.block
            val group = groups.getValue(block.group)
            commands.append("#BlockList", BLOCK_ROW)
            commands.set("$row #Icon.ItemId", block.kind.blockId)
            commands.set("$row #Name.Text", block.name)
            commands.set(
                "$row #Detail.Text",
                surveillanceTranslation("ui.group")
                    .param("kind", block.kind.displayText(playerRef.language))
                    .param("group", group.path),
            )
            commands.set("$row #Where.Text", "${entry.pos.x}, ${entry.pos.y}, ${entry.pos.z}")
            val state = SurveillanceRules.state(block, group, now, service.config)
            commands.set("$row #State.Text", state.shortName())
            commands.set("$row #State.Style.TextColor", state.color())
        }
    }

    // Loaded once per page; reopening the tab loads it again
    private fun requestBlocks(store: Store<EntityStore>) {
        if (blocksRequested) return
        blocksRequested = true
        val world = store.externalData.world
        service.listBlocks(readableGroups().map { it.uuid }) { loaded ->
            world.execute {
                blocks = loaded
                blocksFailed = loaded == null
                val commands = UICommandBuilder()
                buildBlockList(commands)
                sendUpdate(commands, false)
            }
        }
    }

    override fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        when (data.action) {
            SEARCH -> {
                // Patch only the list so the search field keeps focus
                search = data.value.orEmpty()
                val commands = UICommandBuilder()
                buildBlockList(commands)
                sendUpdate(commands, false)
            }
            TOGGLE_ALERTS -> {
                val groupId = data.target?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: return
                val group = alertGroups().find { it.uuid == groupId } ?: return refresh()
                val muted = !service.isMuted(playerRef.uuid, group.uuid)
                service.setMuted(playerRef.uuid, group.uuid, muted)
                val key = if (muted) "tab.alerts.muted" else "tab.alerts.unmuted"
                refresh(surveillanceTranslation(key).param("group", group.path))
            }
        }
    }

    private fun SurveillanceRules.State.color(): String = when (this) {
        SurveillanceRules.State.ACTIVE -> "#6ccf5f"
        SurveillanceRules.State.DORMANT -> "#e0a63a"
        SurveillanceRules.State.DEACTIVATED, SurveillanceRules.State.ORPHANED -> "#8c9bab"
    }

    private fun alertGroups(): List<Group> = playerGroups()
        .filter { SurveillanceRules.canReceiveAlerts(it, playerRef.uuid) }

    private fun readableGroups(): List<Group> = playerGroups()
        .filter { SurveillanceRules.canOpen(it, playerRef.uuid) }

    private fun playerGroups(): List<Group> = service.groupsApi.getGroups(playerRef.uuid).values
        .filter { !it.deleted }
        .sortedBy { it.path.lowercase() }

    private companion object {
        const val BODY = "Pages/Surveillance/SurveillanceTabPage.ui"
        const val ALERT_ROW = "Pages/Surveillance/AlertRow.ui"
        const val BLOCK_ROW = "Pages/Surveillance/BlockRow.ui"

        const val SEARCH = "Search"
        const val TOGGLE_ALERTS = "ToggleAlerts"
    }
}
