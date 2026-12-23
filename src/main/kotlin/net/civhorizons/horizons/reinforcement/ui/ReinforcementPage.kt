package net.civhorizons.horizons.reinforcement.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import com.hypixel.hytale.server.core.ui.DropdownEntryInfo
import com.hypixel.hytale.server.core.ui.LocalizableString
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.menu.ui.BaseMenuPage
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import net.civhorizons.horizons.menu.ui.bindValueChanged
import net.civhorizons.horizons.reinforcement.ReinforcementModule
import net.civhorizons.horizons.reinforcement.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.itemName
import net.civhorizons.horizons.reinforcement.reinforcementTranslation
import java.util.UUID
import kotlin.math.ceil

/**
 * The Reinforcement tab: pick the group new reinforcements go to, the fortify material, bypass, and the mode.
 *
 * Only groups the player can reinforce to are offered. Choices are stored in [ReinforcementService.players], so
 * the mode commands pick them up.
 */
class ReinforcementPage(playerRef: PlayerRef, status: Message? = null) :
    BaseMenuPage(playerRef, ReinforcementModule.MENU_TAB, status) {

    private val service: ReinforcementService get() = Horizons.instance.reinforcementModule.service

    override fun buildPage(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendBody(commands, "Pages/Reinforcement/ReinforcementPage.ui")
        val state = service.players[playerRef.uuid]

        commands.set("#Heading.Text", reinforcementTranslation("ui.heading"))
        commands.set("#Intro.Text", reinforcementTranslation("ui.intro"))
        buildGroups(state.group, commands, events)
        buildMaterials(ref, store, state.fortifyMaterial, commands, events)

        commands.set("#BypassName.Text", reinforcementTranslation("ui.bypass.name"))
        commands.set("#BypassDescription.Text", reinforcementTranslation("ui.bypass.description"))
        commands.set("#BypassCheckBox.Value", state.bypass)
        events.bindValueChanged("#BypassCheckBox", BYPASS)

        commands.set("#ModesHeader.Text", reinforcementTranslation("ui.modes"))
        Mode.entries.forEachIndexed { i, mode ->
            val row = "#ModeList[$i]"
            val key = mode.name.lowercase()
            val active = state.mode == mode
            commands.append("#ModeList", "Pages/Reinforcement/ModeRow.ui")
            commands.set("$row #Name.Text", reinforcementTranslation("ui.mode.$key.name"))
            commands.set("$row #Description.Text", reinforcementTranslation("ui.mode.$key.description"))
            commands.set("$row #Marker.Visible", active)
            commands.set("$row #SelectButton.Text", reinforcementTranslation(if (active) "ui.active" else "ui.select"))
            commands.set("$row #SelectButton.Disabled", active)
            events.bindAction("$row #SelectButton", SET_MODE, mode.name)
        }
    }

    private fun buildGroups(selected: UUID?, commands: UICommandBuilder, events: UIEventBuilder) {
        val groups = service.reinforceableGroups(playerRef.uuid)
        commands.set("#GroupLabel.Text", reinforcementTranslation("ui.group"))
        commands.set("#NoGroupsLabel.Text", reinforcementTranslation("ui.nogroups"))
        commands.set("#NoGroupsLabel.Visible", groups.isEmpty())
        commands.set("#GroupDropdown.Visible", groups.isNotEmpty())
        if (groups.isEmpty()) return

        commands.set(
            "#GroupDropdown.Entries",
            groups.map { DropdownEntryInfo(LocalizableString.fromString(it.path), it.uuid.toString()) },
        )
        groups.find { it.uuid == selected }?.let { commands.set("#GroupDropdown.Value", it.uuid.toString()) }
        events.bindValueChanged("#GroupDropdown", SET_GROUP, capture = "#GroupDropdown.Value")
    }

    private fun buildMaterials(
        ref: Ref<EntityStore>,
        store: Store<EntityStore>,
        selected: String?,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val materials = service.config.materials.entries.sortedBy { it.value.strength }
        commands.set("#MaterialLabel.Text", reinforcementTranslation("ui.material"))
        commands.set(
            "#MaterialDropdown.Entries",
            materials.map { (itemId, _) ->
                val label = Item.getAssetMap().getAsset(itemId)?.translationKey
                    ?.let(LocalizableString::fromMessageId) ?: LocalizableString.fromString(itemId)
                DropdownEntryInfo(label, itemId)
            },
        )
        selected?.takeIf { it in service.config.materials }?.let { commands.set("#MaterialDropdown.Value", it) }
        events.bindValueChanged("#MaterialDropdown", SET_MATERIAL, capture = "#MaterialDropdown.Value")

        commands.set("#MaterialsHeader.Text", reinforcementTranslation("ui.materials"))
        materials.forEachIndexed { i, (itemId, material) ->
            val row = "#MaterialList[$i]"
            commands.append("#MaterialList", "Pages/Reinforcement/MaterialRow.ui")
            commands.set("$row #Icon.ItemId", itemId)
            commands.set("$row #Name.Text", itemName(itemId))
            commands.set(
                "$row #Strength.Text",
                reinforcementTranslation("ui.strength").param("strength", ceil(material.strength).toInt()),
            )
            commands.set(
                "$row #Carried.Text",
                reinforcementTranslation("ui.carried").param("count", service.carried(store, ref, itemId)),
            )
        }
    }

    override fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        val players = service.players
        when (data.action) {
            SET_GROUP -> {
                val group = data.value?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                    ?.takeIf { uuid -> service.reinforceableGroups(playerRef.uuid).any { it.uuid == uuid } } ?: return
                players.update(playerRef.uuid) { it.copy(group = group) }
            }
            SET_MATERIAL -> {
                val material = data.value?.takeIf { it in service.config.materials } ?: return
                players.update(playerRef.uuid) { it.copy(fortifyMaterial = material) }
            }
            BYPASS -> players.update(playerRef.uuid) { it.copy(bypass = !it.bypass) }
            SET_MODE -> setMode(data.target)
        }
    }

    private fun setMode(target: String?) {
        val mode = Mode.entries.find { it.name == target } ?: return
        val state = service.players[playerRef.uuid]
        val needsGroup = mode == Mode.FORTIFY || mode == Mode.REINFORCE
        val error = when {
            needsGroup && state.group?.let(service.groupsApi::getActiveGroup) == null -> "error.nogroup"
            mode == Mode.FORTIFY && service.config.material(state.fortifyMaterial) == null -> "error.nomaterial"
            else -> null
        }
        if (error != null) {
            showStatus(reinforcementTranslation(error))
            return
        }
        service.players.update(playerRef.uuid) { it.copy(mode = mode) }
        val modeName = reinforcementTranslation("ui.mode.${mode.name.lowercase()}.name")
        refresh(reinforcementTranslation("ui.modeset").param("mode", modeName))
    }

    private companion object {
        const val SET_GROUP = "SetGroup"
        const val SET_MATERIAL = "SetMaterial"
        const val BYPASS = "Bypass"
        const val SET_MODE = "SetMode"
    }
}
