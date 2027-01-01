package net.civhorizons.horizons.tasks.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.menu.ui.BaseMenuPage
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import net.civhorizons.horizons.tasks.TasksModule
import net.civhorizons.horizons.tasks.TasksService
import net.civhorizons.horizons.tasks.model.TaskList

/**
 * The Tasks tab: the task lists on the left, and the tasks of the picked one on the right.
 */
class TasksPage(playerRef: PlayerRef) : BaseMenuPage(playerRef, TasksModule.MENU_TAB) {

    private val service: TasksService get() = Horizons.instance.tasksModule.service

    // Starts on the first one they haven't finished
    private var selected: String? = service.lists.let { lists ->
        (lists.find { !service.isFinished(playerRef.uuid, it) } ?: lists.firstOrNull())?.id
    }

    override fun buildPage(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendBody(commands, BODY)
        commands.set("#Heading.Text", tasksTranslation("heading"))
        service.lists.forEachIndexed { i, list ->
            val row = "#TaskLists[$i]"
            commands.append("#TaskLists", LIST_ROW)
            commands.set("$row #Marker.Visible", list.id == selected)
            commands.set("$row #Name.Text", list.name)
            commands.set("$row #Detail.Text", progressText(service.countDone(playerRef.uuid, list), list))
            events.bindAction(row, OPEN, list.id)
        }
        service.lists.find { it.id == selected }?.let { buildTasks(it, commands, events) }
    }

    private fun buildTasks(list: TaskList, commands: UICommandBuilder, events: UIEventBuilder) {
        commands.set("#ListName.Text", list.name)
        commands.set("#ListDescription.Text", list.description)
        val isPinned = service.isPinned(playerRef.uuid, list)
        commands.set("#PinButton.Text", tasksTranslation(if (isPinned) "unpin" else "pin"))
        commands.set("#PinButton.Visible", !service.isFinished(playerRef.uuid, list))
        events.bindAction("#PinButton", if (isPinned) UNPIN else PIN, list.id)
        list.tasks.forEachIndexed { i, task ->
            val row = "#TaskRows[$i]"
            val isDone = service.isDone(playerRef.uuid, task.id)
            commands.append("#TaskRows", TASK_ROW)
            commands.set("$row #Check.Visible", isDone)
            commands.set("$row #Name.Text", task.name)
            commands.set("$row #Description.Text", task.description)
            commands.set("$row #Done.Text", tasksTranslation("done"))
            commands.set("$row #Done.Visible", isDone)
        }
    }

    override fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        val list = service.lists.find { it.id == data.target } ?: return
        when (data.action) {
            OPEN -> selected = list.id
            PIN -> service.pin(playerRef.uuid, list)
            UNPIN -> service.pin(playerRef.uuid, null)
            else -> return
        }
        refresh()
    }

    companion object {
        private const val BODY = "Pages/Tasks/TasksPage.ui"
        private const val LIST_ROW = "Pages/Groups/EntryButton.ui"
        private const val TASK_ROW = "Pages/Tasks/TaskRow.ui"
        private const val OPEN = "OpenList"
        private const val PIN = "PinList"
        private const val UNPIN = "UnpinList"

        /**
         * Bring the Tasks tab up to date if [playerRef] has it open. Can be called from any thread.
         */
        fun refreshFor(playerRef: PlayerRef) {
            val ref = playerRef.reference ?: return
            // A world that is shutting down refuses, and then there is no page to refresh
            runCatching {
                ref.store.externalData.world.execute {
                    if (!ref.isValid) return@execute
                    val page = ref.store.getComponent(ref, Player.getComponentType())?.pageManager?.customPage
                    (page as? TasksPage)?.refresh()
                }
            }
        }
    }
}
