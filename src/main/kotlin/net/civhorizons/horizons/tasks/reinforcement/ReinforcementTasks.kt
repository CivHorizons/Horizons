package net.civhorizons.horizons.tasks.reinforcement

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.FORTIFIED
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.IRONCLAD
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.event.PlayerInspectReinforcementEvent
import net.civhorizons.horizons.reinforcement.event.PlayerReinforceBlockEvent
import net.civhorizons.horizons.reinforcement.event.PlayerTakeBackReinforcementEvent
import net.civhorizons.horizons.tasks.TasksService
import net.civhorizons.horizons.tasks.model.Task
import net.civhorizons.horizons.tasks.model.TaskId
import net.civhorizons.horizons.tasks.model.TaskList
import net.civhorizons.horizons.tasks.ui.tasksTranslation
import kotlin.math.ceil

/**
 * The task list that shows players what else they can do with reinforcements, after Getting Started.
 */
class ReinforcementTasks(private val horizons: Horizons, private val tasks: TasksService) {

    private val reinforcements = horizons.reinforcementModule.service

    val list = list(reinforcements.config.repairDelaySeconds)

    fun register() {
        tasks.register(list)

        val events = horizons.eventRegistry
        events.registerGlobal(PlayerInspectReinforcementEvent::class.java) { tasks.complete(it.player.uuid, INSPECT) }
        events.registerGlobal(PlayerTakeBackReinforcementEvent::class.java) {
            tasks.complete(it.player.uuid, TAKE_BACK)
        }
        events.registerGlobal(PlayerReinforceBlockEvent::class.java, ::onReinforce)
    }

    private fun onReinforce(event: PlayerReinforceBlockEvent) {
        val player = event.player.uuid
        // Hitting blocks doesn't reinforce them in this mode, so they placed it
        if (reinforcements.players[player].mode == Mode.FORTIFY) tasks.complete(player, FORTIFY)
        val material = event.reinforcement.material
        // The same material only replaces a damaged one
        if (event.replaced?.material == material) tasks.complete(player, REPAIR)
        // Their group may have made it for them, so they don't need to craft their own
        CRAFT_TASKS[material].orEmpty().forEach { tasks.complete(player, it) }
    }

    companion object {
        const val ID = "reinforcement"

        val INSPECT = TaskId(ID, "INSPECT")
        val FORTIFY = TaskId(ID, "PLACE_IN_FORTIFY_MODE")
        val TAKE_BACK = TaskId(ID, "TAKE_BACK")
        val REPAIR = TaskId(ID, "REPAIR")
        val CRAFT_IRONCLAD = TaskId(ID, "CRAFT_IRONCLAD")
        val CRAFT_FORTIFIED = TaskId(ID, "CRAFT_FORTIFIED")

        /**
         * The tasks that crafting each item does.
         */
        val CRAFT_TASKS = mapOf(IRONCLAD to listOf(CRAFT_IRONCLAD), FORTIFIED to listOf(CRAFT_FORTIFIED))

        fun list(repairDelaySeconds: Float) = TaskList(
            ID,
            tasksTranslation("$ID.name"),
            tasksTranslation("$ID.description"),
            listOf(
                task(INSPECT, "inspect"),
                task(FORTIFY, "fortify"),
                task(TAKE_BACK, "takeback"),
                Task(
                    REPAIR,
                    tasksTranslation("$ID.repair.name"),
                    tasksTranslation("$ID.repair.description").param("seconds", ceil(repairDelaySeconds).toInt()),
                ),
                task(CRAFT_IRONCLAD, "ironclad"),
                task(CRAFT_FORTIFIED, "fortified"),
            ),
        )

        private fun task(id: TaskId, key: String) =
            Task(id, tasksTranslation("$ID.$key.name"), tasksTranslation("$ID.$key.description"))
    }
}
