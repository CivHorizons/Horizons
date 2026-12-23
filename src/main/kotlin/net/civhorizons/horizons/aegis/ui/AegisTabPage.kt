package net.civhorizons.horizons.aegis.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.aegis.AegisKind
import net.civhorizons.horizons.aegis.AegisModule
import net.civhorizons.horizons.aegis.AegisRules
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.aegis.aegisTranslation
import net.civhorizons.horizons.aegis.displayName
import net.civhorizons.horizons.aegis.displayText
import net.civhorizons.horizons.aegis.shortText
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.menu.ui.BaseMenuPage
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindValueChanged
import kotlin.math.ceil

/**
 * The Aegis tab: every Aegis of the groups where the player can manage them, in every world.
 */
class AegisTabPage(playerRef: PlayerRef, status: Message? = null) :
    BaseMenuPage(playerRef, AegisModule.MENU_TAB, status) {

    private val service: AegisService get() = Horizons.instance.aegisModule.service

    private var search = ""

    override fun buildPage(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendBody(commands, BODY)
        commands.set("#Heading.Text", aegisTranslation("tab.heading"))
        commands.set("#Intro.Text", aegisTranslation("tab.intro"))
        buildKinds(commands)
        commands.set("#BlocksHeader.Text", aegisTranslation("tab.blocks"))
        commands.set("#SearchInput.PlaceholderText", aegisTranslation("tab.search"))
        commands.set("#SearchInput.Value", search)
        events.bindValueChanged("#SearchInput", SEARCH, capture = "#SearchInput.Value")
        buildList(commands)
    }

    private fun buildKinds(commands: UICommandBuilder) {
        AegisKind.entries.forEachIndexed { i, kind ->
            val row = "#KindList[$i]"
            commands.append("#KindList", KIND_ROW)
            commands.set("$row #Icon.ItemId", kind.blockId)
            commands.set("$row #Name.Text", kind.displayName())
            Item.getAssetMap().getAsset(kind.blockId)?.let {
                commands.set("$row #Description.Text", Message.translation(it.descriptionTranslationKey))
            }
        }
    }

    private fun buildList(commands: UICommandBuilder) {
        commands.clear("#BlockList")
        val groups = manageableGroups().associateBy { it.uuid }
        val language = playerRef.language
        val query = search.trim().lowercase()
        val shown = service.ofGroups(groups.keys)
            .filter { entry ->
                val group = groups.getValue(entry.aegis.group)
                query.isEmpty() || group.path.lowercase().contains(query) ||
                    entry.aegis.kind.displayText(language).lowercase().contains(query)
            }
            .sortedWith(compareBy({ groups.getValue(it.aegis.group).path.lowercase() }, { it.aegis.kind }))

        commands.set("#BlockMessage.Visible", shown.isEmpty())
        commands.set("#BlockMessage.Text", aegisTranslation("tab.blocks.empty"))

        val now = System.currentTimeMillis()
        shown.forEachIndexed { i, entry ->
            val row = "#BlockList[$i]"
            val aegis = entry.aegis
            val type = service.config.type(aegis.kind)
            commands.append("#BlockList", BLOCK_ROW)
            commands.set("$row #Icon.ItemId", aegis.kind.blockId)
            commands.set("$row #Name.Text", aegis.kind.displayText(language))
            val group = groups.getValue(aegis.group)
            commands.set("$row #Detail.Text", aegisTranslation("ui.group").param("group", group.path))
            commands.set("$row #Where.Text", "${entry.key.x}, ${entry.key.y}, ${entry.key.z}")
            val state = AegisRules.state(aegis, type, now)
            val strength = AegisRules.strength(aegis, type, now)
            commands.set("$row #Strength.Value", (strength / type.strength).coerceIn(0f, 1f))
            commands.set("$row #State.Style.TextColor", state.color())
            commands.set(
                "$row #State.Text",
                aegisTranslation("tab.state")
                    .param("state", state.shortText(language))
                    .param("strength", ceil(strength).toInt())
                    .param("full", ceil(type.strength).toInt()),
            )
        }
    }

    override fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        if (data.action != SEARCH) return
        // Patch only the list so the search field keeps focus
        search = data.value.orEmpty()
        val commands = UICommandBuilder()
        buildList(commands)
        sendUpdate(commands, false)
    }

    private fun AegisRules.State.color(): String = when (this) {
        AegisRules.State.UP -> "#6ccf5f"
        AegisRules.State.MATURING -> "#5aa9e6"
        AegisRules.State.DOWN -> "#d9594c"
    }

    private fun manageableGroups(): List<Group> = service.groupsApi.getGroups(playerRef.uuid).values
        .filter { AegisRules.canManage(it, playerRef.uuid) }

    private companion object {
        const val BODY = "Pages/Aegis/AegisTabPage.ui"
        const val KIND_ROW = "Pages/Aegis/AegisKindRow.ui"
        const val BLOCK_ROW = "Pages/Aegis/AegisRow.ui"
        const val SEARCH = "Search"
    }
}
