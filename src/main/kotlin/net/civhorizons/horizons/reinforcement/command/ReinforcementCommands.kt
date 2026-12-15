package net.civhorizons.horizons.reinforcement.command

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.command.system.AbstractCommand
import com.hypixel.hytale.server.core.command.system.CommandContext
import com.hypixel.hytale.server.core.command.system.CommandSender
import com.hypixel.hytale.server.core.command.system.ParseResult
import com.hypixel.hytale.server.core.command.system.arguments.types.SingleArgumentType
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand
import com.hypixel.hytale.server.core.command.system.suggestion.SuggestionResult
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.menu.MenuModule
import net.civhorizons.horizons.reinforcement.ReinforcementModule
import net.civhorizons.horizons.reinforcement.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.itemName
import net.civhorizons.horizons.reinforcement.reinforcementTranslation

/**
 * `/reinforce` opens the Horizons menu on the Reinforcement tab. Its subcommands toggle the modes and bypass.
 *
 * Every subcommand also has a top level shortcut, from [shortcuts].
 */
class ReinforceCommand(private val menu: MenuModule, service: ReinforcementService) :
    AbstractPlayerCommand("reinforce", "Manage block reinforcement") {

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADVENTURER)
        addSubCommand(FortifyModeCommand("fortify", menu, service))
        addSubCommand(ReinforceModeCommand("reinforce", menu, service))
        addSubCommand(InfoModeCommand("info", menu, service))
        addSubCommand(BypassCommand("bypass", service))
    }

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        menu.open(ref, store, playerRef, ReinforcementModule.MENU_TAB)
    }

    companion object {
        /**
         * The subcommands as top-level commands, quicker to type.
         */
        fun shortcuts(menu: MenuModule, service: ReinforcementService): List<AbstractCommand> = listOf(
            FortifyModeCommand("rf", menu, service),
            ReinforceModeCommand("rr", menu, service),
            InfoModeCommand("ri", menu, service),
            BypassCommand("rb", service),
        )
    }
}

/**
 * Fortify mode: every block placed is reinforced.
 *
 * - No arguments: toggles the mode, taking the held item as the material if it is one.
 * - `<group>`: picks the group and turns the mode on.
 * - `<group> <material>`: picks both and turns the mode on.
 */
class FortifyModeCommand(name: String, menu: MenuModule, service: ReinforcementService) :
    AbstractPlayerCommand(name, "Toggle fortify mode") {

    private val switch = ModeSwitch(Mode.FORTIFY, menu, service)

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADVENTURER)
        addUsageVariant(GroupVariant(switch, service))
        addUsageVariant(GroupAndMaterialVariant(switch, service))
    }

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        switch.toggle(store, ref, playerRef)
    }
}

/**
 * Reinforce mode: hitting a block while holding a material reinforces it.
 *
 * - No arguments: toggles the mode.
 * - `<group>`: picks the group and turns the mode on.
 */
class ReinforceModeCommand(name: String, menu: MenuModule, service: ReinforcementService) :
    AbstractPlayerCommand(name, "Toggle reinforce mode") {

    private val switch = ModeSwitch(Mode.REINFORCE, menu, service)

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADVENTURER)
        addUsageVariant(GroupVariant(switch, service))
    }

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        switch.toggle(store, ref, playerRef)
    }
}

/**
 * Info mode: hitting a block shows its reinforcement. Toggles the mode.
 */
class InfoModeCommand(name: String, menu: MenuModule, service: ReinforcementService) :
    AbstractPlayerCommand(name, "Toggle reinforcement info mode") {

    private val switch = ModeSwitch(Mode.INFO, menu, service)

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADVENTURER)
    }

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        switch.toggle(store, ref, playerRef)
    }
}

/**
 * Toggles whether the player breaks their own groups' blocks as if they weren't reinforced.
 */
class BypassCommand(name: String, private val service: ReinforcementService) :
    AbstractPlayerCommand(name, "Toggle reinforcement bypass") {

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADVENTURER)
    }

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        val state = service.players.update(playerRef.uuid) { it.copy(bypass = !it.bypass) }
        playerRef.sendMessage(reinforcementTranslation(if (state.bypass) "bypass.on" else "bypass.off"))
    }
}

/**
 * `<group>`: picks the group, then turns the mode on.
 */
private class GroupVariant(private val switch: ModeSwitch, service: ReinforcementService) :
    AbstractPlayerCommand("Pick the group and turn the mode on") {

    private val groupArg = withRequiredArg("group", ARG_GROUP_DESCRIPTION, groupArgType(service))

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        switch.select(store, ref, playerRef, context.get(groupArg), material = null)
    }
}

/**
 * `<group> <material>`: picks the group and the fortify material, then turns the mode on.
 */
private class GroupAndMaterialVariant(private val switch: ModeSwitch, service: ReinforcementService) :
    AbstractPlayerCommand("Pick the group and material and turn the mode on") {

    private val groupArg = withRequiredArg("group", ARG_GROUP_DESCRIPTION, groupArgType(service))
    private val materialArg = withRequiredArg("material", ARG_MATERIAL_DESCRIPTION, materialArgType(service))

    override fun execute(
        context: CommandContext,
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        world: World,
    ) {
        switch.select(store, ref, playerRef, context.get(groupArg), context.get(materialArg))
    }
}

/**
 * Turning one mode on and off, shared by a mode command and its variants.
 *
 * Fortify and reinforce need a group, and fortify a material. When one is missing the Reinforcement tab opens
 * so it can be picked there.
 */
private class ModeSwitch(
    private val mode: Mode,
    private val menu: MenuModule,
    private val service: ReinforcementService,
) {

    /**
     * Turns the mode on or off. Fortify takes the held item as its material if it is one.
     */
    fun toggle(store: Store<EntityStore>, ref: Ref<EntityStore>, playerRef: PlayerRef) {
        val players = service.players
        if (players[playerRef.uuid].mode == mode) {
            players.update(playerRef.uuid) { it.copy(mode = Mode.NONE) }
            playerRef.sendMessage(reinforcementTranslation("mode.off"))
            return
        }

        if (mode == Mode.FORTIFY) {
            val held = InventoryComponent.getItemInHand(store, ref)?.itemId
                ?.takeIf { service.config.material(it) != null }
            if (held != null) players.update(playerRef.uuid) { it.copy(fortifyMaterial = held) }
        }
        activate(store, ref, playerRef)
    }

    /**
     * Picks the group named [group], and the fortify [material] if given, then turns the mode on.
     */
    @Suppress("ReturnCount")
    fun select(
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        playerRef: PlayerRef,
        group: String,
        material: String?,
    ) {
        val picked = service.reinforceableGroups(playerRef.uuid).find { it.name.equals(group, ignoreCase = true) }
        if (picked == null) {
            playerRef.sendMessage(reinforcementTranslation("error.unknowngroup").param("group", group))
            return
        }
        val materialId = material?.let { name ->
            service.config.materials.keys.find { it.equals(name, ignoreCase = true) } ?: run {
                playerRef.sendMessage(reinforcementTranslation("error.unknownmaterial").param("material", name))
                return
            }
        }

        service.players.update(playerRef.uuid) {
            it.copy(group = picked.uuid, fortifyMaterial = materialId ?: it.fortifyMaterial)
        }
        activate(store, ref, playerRef)
    }

    @Suppress("ReturnCount")
    private fun activate(store: Store<EntityStore>, ref: Ref<EntityStore>, playerRef: PlayerRef) {
        val state = service.players[playerRef.uuid]
        val needsGroup = mode == Mode.FORTIFY || mode == Mode.REINFORCE
        val group = state.group?.let(service.groupsApi::getActiveGroup)
        if (needsGroup && group == null) {
            playerRef.sendMessage(reinforcementTranslation("error.nogroup"))
            menu.open(ref, store, playerRef, ReinforcementModule.MENU_TAB)
            return
        }
        val material = state.fortifyMaterial?.takeIf { service.config.material(it) != null }
        if (mode == Mode.FORTIFY && material == null) {
            playerRef.sendMessage(reinforcementTranslation("error.nomaterial"))
            menu.open(ref, store, playerRef, ReinforcementModule.MENU_TAB)
            return
        }

        service.players.update(playerRef.uuid) { it.copy(mode = mode) }
        val message = reinforcementTranslation("mode.${mode.name.lowercase()}")
            .param("group", group?.name.orEmpty())
            .param("material", material?.let(::itemName) ?: reinforcementTranslation("ui.none"))
        playerRef.sendMessage(message)
    }
}

private const val ARG_GROUP_DESCRIPTION = "horizons-reinforcement.command.group.description"
private const val ARG_MATERIAL_DESCRIPTION = "horizons-reinforcement.command.material.description"

/**
 * A group name, suggesting the groups the player can reinforce to.
 */
private fun groupArgType(service: ReinforcementService) = object : SingleArgumentType<String>(
    "horizons-reinforcement.command.group.name",
    "horizons-reinforcement.command.group.usage",
) {
    override fun parse(input: String, parseResult: ParseResult): String = input

    override fun suggest(
        sender: CommandSender,
        textAlreadyEntered: String,
        numParametersTyped: Int,
        result: SuggestionResult,
    ) {
        service.reinforceableGroups(sender.uuid)
            .filter { it.name.startsWith(textAlreadyEntered, ignoreCase = true) }
            .forEach { result.suggest(it.name) }
    }
}

/**
 * A reinforcement material's item id, suggesting the configured materials.
 */
private fun materialArgType(service: ReinforcementService) = object : SingleArgumentType<String>(
    "horizons-reinforcement.command.material.name",
    "horizons-reinforcement.command.material.usage",
) {
    override fun parse(input: String, parseResult: ParseResult): String = input

    override fun suggest(
        sender: CommandSender,
        textAlreadyEntered: String,
        numParametersTyped: Int,
        result: SuggestionResult,
    ) {
        service.config.materials.entries.sortedBy { it.value.strength }
            .filter { it.key.startsWith(textAlreadyEntered, ignoreCase = true) }
            .forEach { result.suggest(it.key) }
    }
}
