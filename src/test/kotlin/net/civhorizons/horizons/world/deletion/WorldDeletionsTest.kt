package net.civhorizons.horizons.world.deletion

import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createDirectory
import kotlin.io.path.deleteExisting
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WorldDeletionsTest {

    @TempDir
    lateinit var worlds: Path

    private val world = UUID.randomUUID()
    private val loaded = ConcurrentHashMap.newKeySet<UUID>()
    private val deleted = CopyOnWriteArrayList<UUID>()
    private val warnings = CopyOnWriteArrayList<String>()
    private val errors = CopyOnWriteArrayList<String>()
    private var isSaved: (UUID) -> Boolean = { false }
    private val deletions =
        WorldDeletions({ it in loaded }, { isSaved(it) }, {}, warnings::add, { message, _ -> errors += message })
    private val removal = CompletableFuture<Boolean>()

    private lateinit var folder: Path

    @BeforeTest
    fun setUp() {
        folder = worlds.resolve("outpost").createDirectory()
        deletions.onDeleted(deleted::add)
    }

    private fun removing(from: Path = folder) = deletions.removing(world, from, deletes = true) { removal }

    private fun removed(value: Boolean = true) {
        removal.complete(value)
        deletions.finishChecks(TIMEOUT)
    }

    private fun expectKept(reason: String) {
        assertTrue(deleted.isEmpty())
        assertContains(warnings.single(), reason)
    }

    @Test
    fun `a world is deleted once its removal ends and its folder is gone`() {
        removing()
        folder.deleteExisting()
        assertTrue(deleted.isEmpty())
        removed()

        assertEquals(listOf(world), deleted)
        assertTrue(warnings.isEmpty() && errors.isEmpty())
    }

    @Test
    fun `listeners don't run on the thread the removal ends on, and finishing waits for them`() {
        val threads = CopyOnWriteArrayList<Thread>()
        deletions.onDeleted {
            Thread.sleep(100)
            threads += Thread.currentThread()
        }
        removing()
        folder.deleteExisting()
        removed()

        assertNotEquals(Thread.currentThread(), threads.single())
    }

    @Test
    fun `finishing gives up on a removal that never ends`() {
        removing()
        folder.deleteExisting()
        deletions.finishChecks(50)

        assertTrue(deleted.isEmpty())
    }

    @Test
    fun `a world that only unloads isn't deleted, even if its folder is gone, and its removal is left alone`() {
        folder.deleteExisting()
        var asked = false
        deletions.removing(world, folder, deletes = false) {
            asked = true
            CompletableFuture.completedFuture(true)
        }
        deletions.finishChecks(TIMEOUT)

        assertFalse(asked)
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun `a cancelled removal deletes nothing`() {
        removing()
        folder.deleteExisting()
        removed(false)

        assertTrue(deleted.isEmpty())
    }

    @Test
    fun `a removal that fails deletes nothing`() {
        removing()
        folder.deleteExisting()
        removal.completeExceptionally(IllegalStateException("still ticking"))
        deletions.finishChecks(TIMEOUT)

        assertTrue(deleted.isEmpty())
        assertEquals(1, errors.size)
    }

    @Test
    fun `a world whose folder is still there isn't deleted`() {
        removing()
        removed()

        expectKept("may still be there")
    }

    @Test
    fun `a world whose folder can't be looked up isn't deleted`() {
        // Too long a name to look up, so there is no telling
        val unreadable = worlds.resolve("x".repeat(5_000))
        assertFalse(Files.exists(unreadable) || Files.notExists(unreadable))
        removing(unreadable)
        removed()

        expectKept("may still be there")
    }

    @Test
    fun `a world isn't deleted when the folder of all worlds is missing too`() {
        removing(worlds.resolve("missing").resolve("outpost"))
        removed()

        expectKept("may still be there")
    }

    @Test
    fun `a world still loaded from a copy of its folder isn't deleted`() {
        removing()
        folder.deleteExisting()
        loaded += world
        removed()

        expectKept("it is loaded")
    }

    @Test
    fun `a world isn't deleted until every folder it was loaded from is gone, wherever they are`() {
        val copy = worlds.resolve("elsewhere").createDirectory()
        deletions.configLoaded(world, folder, deletesAtStart = false)
        deletions.configLoaded(world, copy, deletesAtStart = false)
        folder.deleteExisting()
        removing()
        removed()
        expectKept("another folder it was loaded from")

        copy.deleteExisting()
        removing(copy)
        deletions.finishChecks(TIMEOUT)
        assertEquals(listOf(world), deleted)
    }

    @Test
    fun `a world with a copy on disk isn't deleted`() {
        isSaved = { it == world }
        removing()
        folder.deleteExisting()
        removed()

        expectKept("holds a copy")
    }

    @Test
    fun `a world isn't deleted when the worlds on disk can't be read`() {
        isSaved = { throw IOException("unreadable") }
        removing()
        folder.deleteExisting()
        removed()

        expectKept("unreadable")
    }

    @Test
    fun `a world loaded from a copy while looking through the disk isn't deleted`() {
        isSaved = {
            loaded += it
            false
        }
        removing()
        folder.deleteExisting()
        removed()

        expectKept("just loaded")
    }

    @Test
    fun `worlds deleted as the server starts count once it has started, if they are gone`() {
        deletions.configLoaded(world, folder, deletesAtStart = true)
        deletions.configLoaded(UUID.randomUUID(), worlds.resolve("failed").createDirectory(), deletesAtStart = true)
        folder.deleteExisting()
        deletions.finishChecks(TIMEOUT)
        assertTrue(deleted.isEmpty())

        deletions.allWorldsLoaded()
        deletions.finishChecks(TIMEOUT)

        assertEquals(listOf(world), deleted)
    }

    @Test
    fun `a world to be deleted at the next start isn't deleted in this one`() {
        deletions.allWorldsLoaded()
        deletions.configLoaded(world, folder, deletesAtStart = true)
        folder.deleteExisting()
        deletions.allWorldsLoaded()
        deletions.finishChecks(TIMEOUT)

        assertTrue(deleted.isEmpty())
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
