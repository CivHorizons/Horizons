package net.civhorizons.horizons.world.deletion

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.ExtraInfo
import com.hypixel.hytale.server.core.util.BsonUtil
import org.bson.BsonDocument
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.io.path.createDirectories
import kotlin.io.path.createDirectory
import kotlin.io.path.createParentDirectories
import kotlin.io.path.createSymbolicLinkPointingTo
import kotlin.io.path.deleteExisting
import kotlin.io.path.writeText
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Finding a world among the folders on disk, with configs written the way Hytale writes them.
 */
@Tag("integration")
class SavedWorldsTest {

    @TempDir
    lateinit var temp: Path

    private val world = UUID.randomUUID()
    private val root by lazy { temp.resolve("worlds").createDirectory() }
    private val saved = SavedWorlds { root }

    @BeforeTest
    fun addUnrelatedWorlds() {
        save("default/config.json", UUID.randomUUID())
        save("default/config.json.bak", UUID.randomUUID())
        write("default/db/000001.sst", "chunks")
        write("default/resources/Time.json", "{}")
        save("events/spring/config.json", UUID.randomUUID())
    }

    private fun save(config: String, id: UUID, folder: Path = root) {
        val document = BsonDocument("UUID", Codec.UUID_BINARY.encode(id, ExtraInfo.THREAD_LOCAL.get()))
        BsonUtil.writeDocument(folder.resolve(config), document, false).join()
    }

    private fun write(file: String, text: String) = root.resolve(file).createParentDirectories().writeText(text)

    private fun expectNoTelling() {
        assertFailsWith<IOException> { saved.contains(world) }
    }

    @Test
    fun `unrelated worlds don't count, nor does an empty folder`() {
        root.resolve("empty").createDirectories()

        assertFalse(saved.contains(world))
    }

    @Test
    fun `a deleted world whose folder was copied isn't deleted`() {
        val event = root.resolve("event")
        save("event/config.json", world)
        event.toFile().copyRecursively(root.resolve("event2").toFile())
        val deleted = mutableListOf<UUID>()
        val deletions = WorldDeletions({ false }, saved::contains, {}, {}, { _, _ -> })
        deletions.onDeleted(deleted::add)
        fun delete(name: String) {
            root.resolve(name).toFile().deleteRecursively()
            deletions.removing(world, root.resolve(name), deletes = true) { CompletableFuture.completedFuture(true) }
            deletions.finishChecks(5_000)
        }

        delete("event")
        assertTrue(deleted.isEmpty())

        delete("event2")
        assertEquals(listOf(world), deleted)
    }

    @Test
    fun `a copy is found by its config, backup or old config`() {
        for (config in listOf("config.json", "config.json.bak", "config.bson")) {
            val id = UUID.randomUUID()
            save("copy of $config/$config", id)
            assertTrue(saved.contains(id), config)
        }
    }

    @Test
    fun `a copy is found by a backup beside another world's config`() {
        save("copy/config.json", UUID.randomUUID())
        save("copy/config.json.bak", world)

        assertTrue(saved.contains(world))
    }

    @Test
    fun `nested copies are found, in plain folders, in other worlds, and by names a world's data has`() {
        for (folder in listOf("a/b/c", "default/inner", "default/db", "events/resources", "db", "db/inner")) {
            val id = UUID.randomUUID()
            save("$folder/config.json", id)
            assertTrue(saved.contains(id), folder)
        }
        assertFalse(saved.contains(world))
    }

    @Test
    fun `a copy behind a link is found, and links in circles end`() {
        root.resolve("events/circle").createSymbolicLinkPointingTo(root)
        assertFalse(saved.contains(world))

        val elsewhere = temp.resolve("elsewhere").createDirectory()
        save("config.json", world, elsewhere)
        root.resolve("linked").createSymbolicLinkPointingTo(elsewhere)
        assertTrue(saved.contains(world))
    }

    @Test
    fun `there is no telling with a config that names no world`() {
        val texts = listOf("", "{", "not json", "{}", """{"UUID": null}""", """{"UUID": "short"}""", """{"UUID": 5}""")
        for (text in texts) {
            write("broken/config.json", text)
            assertFailsWith<IOException>(text) { saved.contains(world) }
        }
    }

    @Test
    fun `there is no telling with a broken backup, even beside a good config`() {
        save("copy/config.json", UUID.randomUUID())
        write("copy/config.json.bak", "{")

        expectNoTelling()
    }

    @Test
    fun `there is no telling with a config that can't be read`() {
        root.resolve("odd/config.json").createDirectories()

        expectNoTelling()
    }

    @Test
    fun `there is no telling with a world that has lost its config`() {
        root.resolve("lost/db").createDirectories()

        expectNoTelling()
    }

    @Test
    fun `there is no telling with a broken link, until it is gone`() {
        val link = root.resolve("linked").createSymbolicLinkPointingTo(temp.resolve("missing"))
        expectNoTelling()

        link.deleteExisting()
        assertFalse(saved.contains(world))
    }

    @Test
    fun `there is no telling without the folder of all worlds`() {
        assertFailsWith<IOException> { SavedWorlds { root.resolve("missing") }.contains(world) }
    }
}
