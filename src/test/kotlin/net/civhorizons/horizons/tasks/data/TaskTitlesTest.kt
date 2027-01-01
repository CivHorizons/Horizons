package net.civhorizons.horizons.tasks.data

import com.hypixel.hytale.server.core.Message
import net.civhorizons.horizons.tasks.data.TaskTitles.Companion.SHOWN_MILLIS
import net.civhorizons.horizons.tasks.model.TaskTitle
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class TaskTitlesTest {

    private val titles = TaskTitles()
    private val connection = Any()

    private fun title() = TaskTitle(Message.empty(), Message.empty(), isMajor = false)

    @Test
    fun `titles come in order, each once the last is gone`() {
        val (first, second) = List(2) { title() }
        titles.add(connection, first)
        titles.add(connection, second)

        assertSame(first, titles.next(connection, 1))
        assertNull(titles.next(connection, SHOWN_MILLIS))
        assertSame(second, titles.next(connection, 1 + SHOWN_MILLIS))
        assertNull(titles.next(connection, 1 + 2 * SHOWN_MILLIS))
    }

    @Test
    fun `a closed connection is forgotten, and others keep their titles`() {
        val other = Any()
        val kept = title()
        titles.add(connection, title())
        titles.add(other, kept)
        titles.forget(connection)
        assertNull(titles.next(connection, 1))
        assertSame(kept, titles.next(other, 1))
    }
}
