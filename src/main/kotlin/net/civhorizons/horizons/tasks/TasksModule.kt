package net.civhorizons.horizons.tasks

import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.universe.Universe
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.menu.command.OpenMenuCommand
import net.civhorizons.horizons.menu.ui.MenuTab
import net.civhorizons.horizons.tasks.data.PinWriteDomain
import net.civhorizons.horizons.tasks.data.TaskRepository
import net.civhorizons.horizons.tasks.data.TaskWriteDomain
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks
import net.civhorizons.horizons.tasks.system.CraftTaskSystem
import net.civhorizons.horizons.tasks.system.TaskTitleSystem
import net.civhorizons.horizons.tasks.ui.TasksPage
import net.civhorizons.horizons.tasks.ui.tasksTranslation

/**
 * Lists of things for players to do, in a tab of the Horizons menu.
 */
class TasksModule(horizons: Horizons) : HorizonsModule(horizons) {

    lateinit var service: TasksService
        private set

    override fun setup() {
        val database = horizons.databaseModule
        service = TasksService(
            database.writer.register(TaskWriteDomain),
            database.writer.register(PinWriteDomain),
        ) { Universe.get().getPlayer(it) }
        val repository = TaskRepository(database.dataSource)
        service.load(repository.loadAll(), repository.loadPins())

        horizons.entityStoreRegistry.registerSystem(TaskTitleSystem(service.titles))
        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) {
            service.titles.forget(it.playerRef)
        }

        // In the order the tab lists them
        val gettingStarted = GettingStarted(horizons, service)
        gettingStarted.register()
        ReinforcementTasks(horizons, service).register()

        // One system for every list, as the game only takes one of each class
        val craftTasks = listOf(gettingStarted.craftTasks, ReinforcementTasks.CRAFT_TASKS)
            .flatMap { it.entries }
            .groupBy({ it.key }, { it.value })
            .mapValues { it.value.flatten() }
        horizons.entityStoreRegistry.registerSystem(
            CraftTaskSystem(service, craftTasks, horizons.metricsModule.systemMetrics),
        )

        val menu = horizons.menuModule
        menu.register(
            MenuTab(
                MENU_TAB,
                tasksTranslation("tab.title"),
                "Pages/Tasks/TasksTab.ui",
                isSuggested = { !service.isFinished(it, gettingStarted.list) },
            ) { TasksPage(it) },
        )
        horizons.commandRegistry.registerCommand(OpenMenuCommand(menu, MENU_TAB, "See what there is to do"))
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("TasksModule")

        const val MENU_TAB = "tasks"
    }
}
