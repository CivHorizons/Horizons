package net.civhorizons.horizons.aegis.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.aegis.Aegis
import net.civhorizons.horizons.aegis.AegisConfig.AegisType
import net.civhorizons.horizons.aegis.AegisKey
import net.civhorizons.horizons.aegis.AegisModule
import net.civhorizons.horizons.aegis.AegisRules
import net.civhorizons.horizons.aegis.AegisRules.State
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.aegis.aegisTranslation
import net.civhorizons.horizons.aegis.displayText
import net.civhorizons.horizons.aegis.itemText
import net.civhorizons.horizons.menu.menuTranslation
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import java.util.UUID
import kotlin.math.ceil

/**
 * An Aegis block's own page: its kind, group, state and strength, and repairs.
 *
 * Only for members who can manage Aegis, who are also the ones who can repair.
 *
 * @param key where the block is. The page only acts on the activation it was opened for.
 */
class AegisPage(
    playerRef: PlayerRef,
    private val service: AegisService,
    private val world: World,
    private val key: AegisKey,
    private val aegisId: UUID,
) : InteractiveCustomUIPage<MenuPageEvent>(playerRef, CustomPageLifetime.CanDismiss, MenuPageEvent.CODEC) {

    private var status: Message? = null

    override fun build(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        commands.append(PAGE)
        val message = status
        commands.set("#Status.Visible", message != null)
        if (message != null) commands.set("#Status.Text", message)

        val aegis = service.find(key, aegisId)
        val group = aegis?.let(service::group)
        if (aegis == null || group == null) {
            commands.set("#PageTitle.Text", aegisTranslation("ui.gone"))
            commands.set("#Details.Visible", false)
            return
        }
        val type = service.config.type(aegis.kind)
        val now = System.currentTimeMillis()
        val language = playerRef.language

        commands.set("#PageTitle.Text", aegis.kind.displayText(language))
        commands.set("#GroupLabel.Text", aegisTranslation("ui.group").param("group", group.name))
        commands.set(
            "#WhereLabel.Text",
            aegisTranslation("ui.where").param("x", key.x).param("y", key.y).param("z", key.z),
        )
        commands.set("#StateLabel.Text", describeState(aegis, type, now))
        commands.set(
            "#StrengthLabel.Text",
            aegisTranslation("ui.strength")
                .param("strength", whole(AegisRules.strength(aegis, type, now)))
                .param("max", whole(AegisRules.maxStrength(aegis, type, now))),
        )
        buildRepair(aegis, type, now, countRepairItems(ref, store, type), commands, events)
    }

    private fun describeState(aegis: Aegis, type: AegisType, now: Long): Message =
        when (val state = AegisRules.state(aegis, type, now)) {
            State.MATURING -> aegisTranslation("state.maturing")
                .param("hours", ceil((AegisRules.maturesAt(aegis, type) - now) / HOUR_MILLIS).toInt().coerceAtLeast(1))
                .param("full", whole(type.strength))
            else -> aegisTranslation("state.${state.name.lowercase()}")
        }

    @Suppress("LongParameterList")
    private fun buildRepair(
        aegis: Aegis,
        type: AegisType,
        now: Long,
        have: Int,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val item = type.repairItem
        val cost = AegisRules.repairCost(aegis, type, now)
        if (item == null || cost == null) {
            commands.set("#RepairLabel.Text", aegisTranslation("ui.repair.none"))
            commands.set("#RepairButton.Visible", false)
            return
        }
        val itemName = itemText(playerRef.language, item)
        commands.set(
            "#RepairLabel.Text",
            if (cost == 0) {
                aegisTranslation("ui.repair.full")
            } else {
                aegisTranslation("ui.repair.cost").param("count", cost).param("item", itemName).param("have", have)
            },
        )
        commands.set("#RepairButton.Text", aegisTranslation("ui.repair"))
        commands.set("#RepairButton.Disabled", cost == 0 || have == 0)
        events.bindAction("#RepairButton", REPAIR)
    }

    // A failed action must never break the page. Log it and tell the player.
    @Suppress("TooGenericExceptionCaught")
    override fun handleDataEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        try {
            if (data.action == REPAIR) repair(ref, store)
        } catch (e: Exception) {
            AegisModule.LOGGER.atSevere().withCause(e).log("Error handling Aegis action %s", data.action)
            refresh(menuTranslation("error.unexpected"))
        }
    }

    @Suppress("ReturnCount")
    private fun repair(ref: Ref<EntityStore>, store: Store<EntityStore>) {
        val aegis = service.find(key, aegisId) ?: return refresh()
        if (!AegisRules.canManage(service.group(aegis), playerRef.uuid)) {
            return refresh(aegisTranslation("ui.nopermission"))
        }
        val type = service.config.type(aegis.kind)
        val item = type.repairItem ?: return refresh()
        val cost = AegisRules.repairCost(aegis, type, System.currentTimeMillis()) ?: return refresh()
        val items = minOf(cost, countRepairItems(ref, store, type))
        if (items <= 0) return refresh(aegisTranslation(if (cost == 0) "ui.repair.full" else "ui.repair.noitems"))

        if (!inventory(ref, store).removeItemStack(ItemStack(item, items)).succeeded()) {
            return refresh(aegisTranslation("ui.repair.noitems"))
        }
        service.repair(key, aegis, items)
        refresh(aegisTranslation("ui.repaired").param("count", items).param("item", itemText(playerRef.language, item)))
    }

    private fun countRepairItems(ref: Ref<EntityStore>, store: Store<EntityStore>, type: AegisType): Int {
        val item = type.repairItem ?: return 0
        return inventory(ref, store).countItemStacks { it.itemId == item }
    }

    private fun inventory(ref: Ref<EntityStore>, store: Store<EntityStore>) =
        InventoryComponent.getCombined(store, ref, *InventoryComponent.HOTBAR_UTILITY_CONSUMABLE_STORAGE)

    private fun refresh(message: Message? = null) {
        status = message
        rebuild()
    }

    private companion object {
        const val PAGE = "Pages/Aegis/AegisPage.ui"
        const val REPAIR = "Repair"
        const val HOUR_MILLIS = 3_600_000.0

        fun whole(strength: Float): Int = ceil(strength).toInt()
    }
}
