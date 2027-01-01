package net.civhorizons.horizons.tasks.gettingstarted

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.discord.event.PlayerLinkDiscordEvent
import net.civhorizons.horizons.groups.event.PlayerJoinGroupEvent
import net.civhorizons.horizons.reinforcement.event.PlayerReinforceBlockEvent
import net.civhorizons.horizons.reinforcement.ui.LockedRattle
import net.civhorizons.horizons.tasks.TasksModule
import net.civhorizons.horizons.tasks.TasksService
import net.civhorizons.horizons.tasks.model.Task
import net.civhorizons.horizons.tasks.model.TaskId
import net.civhorizons.horizons.tasks.model.TaskList
import net.civhorizons.horizons.tasks.ui.tasksTranslation
import net.civhorizons.horizons.util.onWorldThread

/**
 * The task list that teaches new players the basics.
 */
class GettingStarted(private val horizons: Horizons, private val tasks: TasksService) {

    // Without the bot, nobody could ever finish the list
    private val canLink = horizons.discordModule.canLink

    val list = list(canLink)

    /**
     * The tasks that crafting each item does.
     */
    val craftTasks: Map<String, List<TaskId>> =
        mapOf(BENCH to listOf(CRAFT_BENCH)) +
            // They had a bench to use, such as their group's, so they don't need one of their own
            horizons.reinforcementModule.service.config.materials.keys
                .associateWith { listOf(CRAFT_BENCH, CRAFT_REINFORCEMENT) }

    fun register() {
        tasks.register(list)

        watchGroups()
        watchReinforcements()
        if (canLink) watchLinks()
    }

    private fun watchGroups() {
        val groups = horizons.groupsModule.service
        horizons.eventRegistry.registerGlobal(PlayerJoinGroupEvent::class.java) {
            tasks.complete(it.player, JOIN_GROUP)
        }
        // They may have joined one before there was a task for it
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) { event ->
            event.onWorldThread { if (groups.getGroups(it).isNotEmpty()) tasks.complete(it.uuid, JOIN_GROUP) }
        }
    }

    private fun watchReinforcements() {
        horizons.eventRegistry.registerGlobal(PlayerReinforceBlockEvent::class.java) {
            if (it.location.blockType?.let(LockedRattle::rattles) == true) tasks.complete(it.player.uuid, REINFORCE)
        }
    }

    private fun watchLinks() {
        val discord = horizons.discordModule.service
        horizons.eventRegistry.registerGlobal(PlayerLinkDiscordEvent::class.java) {
            tasks.complete(it.player, LINK_DISCORD)
        }
        // They may have linked while the server was down, or before there was a task for it
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) { event ->
            event.onWorldThread { player ->
                if (tasks.isDone(player.uuid, LINK_DISCORD)) return@onWorldThread
                discord.isLinked(player.uuid).whenComplete { isLinked, e ->
                    when {
                        e != null -> TasksModule.LOGGER.atWarning().withCause(e)
                            .log("Couldn't tell if ${player.username} has linked their Discord account")
                        isLinked -> tasks.complete(player.uuid, LINK_DISCORD)
                    }
                }
            }
        }
    }

    companion object {
        const val ID = "getting-started"

        private const val BENCH = "Horizons_Bench_Reinforcement"

        val JOIN_GROUP = TaskId(ID, "JOIN_GROUP")
        val CRAFT_BENCH = TaskId(ID, "CRAFT_BENCH")
        val CRAFT_REINFORCEMENT = TaskId(ID, "CRAFT_REINFORCEMENT")
        val REINFORCE = TaskId(ID, "REINFORCE_CHEST_OR_DOOR")
        val LINK_DISCORD = TaskId(ID, "LINK_DISCORD")

        fun list(canLink: Boolean) = TaskList(
            ID,
            tasksTranslation("$ID.name"),
            tasksTranslation("$ID.description"),
            listOfNotNull(
                task(JOIN_GROUP, "group"),
                task(CRAFT_BENCH, "bench"),
                task(CRAFT_REINFORCEMENT, "reinforcement"),
                task(REINFORCE, "reinforce"),
                task(LINK_DISCORD, "discord").takeIf { canLink },
            ),
            isPinnedByDefault = true,
        )

        private fun task(id: TaskId, key: String) =
            Task(id, tasksTranslation("$ID.$key.name"), tasksTranslation("$ID.$key.description"))
    }
}
