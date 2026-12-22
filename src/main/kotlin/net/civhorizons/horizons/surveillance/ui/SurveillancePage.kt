package net.civhorizons.horizons.surveillance.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.menu.menuTranslation
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import net.civhorizons.horizons.menu.ui.bindValueChanged
import net.civhorizons.horizons.surveillance.LogAction
import net.civhorizons.horizons.surveillance.LogEntry
import net.civhorizons.horizons.surveillance.SurveillanceKey
import net.civhorizons.horizons.surveillance.SurveillanceKind
import net.civhorizons.horizons.surveillance.SurveillanceModule
import net.civhorizons.horizons.surveillance.SurveillanceRules
import net.civhorizons.horizons.surveillance.SurveillanceService
import net.civhorizons.horizons.surveillance.describe
import net.civhorizons.horizons.surveillance.displayText
import net.civhorizons.horizons.surveillance.surveillanceTranslation
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * A Sentry's or Sentinel's own page: its name and state and, for Sentinels, its log.
 *
 * Renaming needs Manage Sentries and Sentinels; the log needs Read Logs.
 *
 * @param key where the block is. The page only acts on the activation it was opened for.
 */
@Suppress("TooManyFunctions")
class SurveillancePage(
    playerRef: PlayerRef,
    private val service: SurveillanceService,
    private val world: World,
    private val key: SurveillanceKey,
    private val blockId: UUID,
) : InteractiveCustomUIPage<MenuPageEvent>(playerRef, CustomPageLifetime.CanDismiss, MenuPageEvent.CODEC) {

    /**
     * Which entries the log shows.
     */
    private enum class Filter(val actions: Set<LogAction>) {
        ALL(LogAction.entries.toSet()),
        MOVEMENT(setOf(LogAction.ENTER, LogAction.EXIT)),
        BLOCKS(setOf(LogAction.BREAK, LogAction.PLACE)),
        CONTAINERS(setOf(LogAction.OPEN_CONTAINER)),
        FIGHTS(setOf(LogAction.KILL, LogAction.DEATH)),
    }

    private var status: Message? = null
    private var search = ""
    private var filter = Filter.ALL

    // Null until loaded
    private var log: List<LogEntry>? = null
    private var logFailed = false
    private var logRequested = false

    override fun build(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        commands.append(PAGE)
        renderStatus(commands)

        val found = service.find(world, key, blockId)
        val group = found?.let { service.group(it.block) }
        if (found == null || group == null) {
            commands.set("#PageTitle.Text", surveillanceTranslation("ui.gone"))
            hideAll(commands)
            return
        }
        val block = found.block
        val now = System.currentTimeMillis()
        val canManage = SurveillanceRules.canManage(group, playerRef.uuid)

        commands.set("#PageTitle.Text", block.name)
        commands.set(
            "#GroupLabel.Text",
            surveillanceTranslation("ui.group")
                .param("kind", block.kind.displayText(playerRef.language))
                .param("group", group.path),
        )
        commands.set("#StateLabel.Text", service.state(block, now).describe(block, now))

        commands.set("#RenameSection.Visible", canManage)
        commands.set("#NameInput.Value", block.name)
        commands.set("#RenameButton.Text", surveillanceTranslation("ui.rename"))
        events.bindAction("#RenameButton", RENAME, capture = "#NameInput.Value")

        buildLogSection(group, block.kind, commands, events)
    }

    private fun buildLogSection(
        group: Group,
        kind: SurveillanceKind,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val showLog = kind == SurveillanceKind.SENTINEL
        commands.set("#LogSection.Visible", showLog)
        if (!showLog) return

        commands.set("#LogHeader.Text", surveillanceTranslation("ui.log"))
        if (!SurveillanceRules.canReadLogs(group, playerRef.uuid)) {
            commands.set("#Filters.Visible", false)
            commands.set("#SearchInput.Visible", false)
            commands.set("#LogMessage.Text", surveillanceTranslation("ui.log.nopermission"))
            return
        }

        Filter.entries.forEachIndexed { i, option ->
            val button = "#Filters[$i] #Button"
            commands.append("#Filters", FILTER_BUTTON)
            commands.set("$button.Text", surveillanceTranslation("filter.${option.name.lowercase()}"))
            commands.set("$button.Disabled", option == filter)
            events.bindAction(button, FILTER, option.name)
        }
        commands.set("#SearchInput.PlaceholderText", surveillanceTranslation("ui.log.search"))
        commands.set("#SearchInput.Value", search)
        events.bindValueChanged("#SearchInput", SEARCH, capture = "#SearchInput.Value")

        buildLogList(commands)
        requestLog()
    }

    private fun buildLogList(commands: UICommandBuilder) {
        commands.clear("#LogList")
        val entries = log
        val message = when {
            logFailed -> surveillanceTranslation("ui.log.failed")
            entries == null -> surveillanceTranslation("ui.log.loading")
            else -> null
        }
        val query = search.trim().lowercase()
        val shown = entries.orEmpty()
            .filter { it.action in filter.actions }
            .filter { query.isEmpty() || it.username.orEmpty().lowercase().contains(query) }

        commands.set("#LogMessage.Visible", message != null || (entries != null && shown.isEmpty()))
        commands.set("#LogMessage.Text", message ?: surveillanceTranslation("ui.log.empty"))
        shown.forEachIndexed { i, entry ->
            val row = "#LogList[$i]"
            commands.append("#LogList", LOG_ROW)
            commands.set("$row #Time.Text", TIME_FORMAT.format(Instant.ofEpochMilli(entry.at)))
            commands.set("$row #Player.Text", entry.username ?: "?")
            commands.set("$row #Text.Text", entry.describe(playerRef.language))
            commands.set("$row #Where.Text", "${entry.x}, ${entry.y}, ${entry.z}")
        }
    }

    private fun requestLog() {
        if (logRequested) return
        logRequested = true
        service.loadLog(world, blockId) { loaded ->
            log = loaded
            logFailed = loaded == null
            val commands = UICommandBuilder()
            buildLogList(commands)
            sendUpdate(commands, false)
        }
    }

    // A failed action must never break the page. Log it and tell the player.
    @Suppress("TooGenericExceptionCaught")
    override fun handleDataEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        try {
            handle(data)
        } catch (e: Exception) {
            SurveillanceModule.LOGGER.atSevere().withCause(e).log("Error handling surveillance action %s", data.action)
            refresh(menuTranslation("error.unexpected"))
        }
    }

    @Suppress("ReturnCount")
    private fun handle(data: MenuPageEvent) {
        val found = service.find(world, key, blockId) ?: return refresh()
        val block = found.block
        val group = service.group(block) ?: return refresh()

        when (data.action) {
            SEARCH -> {
                // Patch only the list so the search field keeps focus
                search = data.value.orEmpty()
                val commands = UICommandBuilder()
                buildLogList(commands)
                sendUpdate(commands, false)
            }
            FILTER -> {
                filter = Filter.entries.find { it.name == data.target } ?: filter
                refresh()
            }
            RENAME -> {
                if (!SurveillanceRules.canManage(group, playerRef.uuid)) {
                    return refresh(surveillanceTranslation("ui.nopermission"))
                }
                val name = Group.validateName(data.value.orEmpty())
                    ?: return refresh(surveillanceTranslation("ui.badname"))
                block.name = name
                service.save(found.key, block)
                refresh(surveillanceTranslation("ui.renamed"))
            }
        }
    }

    private fun refresh(message: Message? = null) {
        status = message
        rebuild()
    }

    private fun renderStatus(commands: UICommandBuilder) {
        val message = status
        commands.set("#Status.Visible", message != null)
        if (message != null) commands.set("#Status.Text", message)
    }

    private fun hideAll(commands: UICommandBuilder) {
        commands.set("#Details.Visible", false)
        commands.set("#LogSection.Visible", false)
    }

    private companion object {
        const val PAGE = "Pages/Surveillance/SurveillancePage.ui"
        const val FILTER_BUTTON = "Pages/Surveillance/FilterButton.ui"
        const val LOG_ROW = "Pages/Surveillance/LogRow.ui"

        const val RENAME = "Rename"
        const val FILTER = "Filter"
        const val SEARCH = "Search"

        val TIME_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC)
    }
}
