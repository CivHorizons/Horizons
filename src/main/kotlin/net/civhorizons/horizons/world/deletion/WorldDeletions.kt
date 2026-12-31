package net.civhorizons.horizons.world.deletion

import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Which worlds are permanently deleted, for modules to delete what they saved for them.
 *
 * Hytale says when a world leaves memory, but not when its files are deleted. So a world only counts as deleted once
 * Hytale was to delete it, its folder is gone, and no other folder holds a copy of it, which would be the same world.
 * If there is any doubt it counts as existing, since data left behind does no harm, but a world that lost its data is
 * unprotected. Copies outside the server's folder of worlds can't be found, unless they were loaded since it started.
 *
 * @param isLoaded whether a world is in memory
 * @param isSaved whether a world is in the server's folder of worlds. Throws if there is no telling.
 */
class WorldDeletions(
    private val isLoaded: (UUID) -> Boolean,
    private val isSaved: (UUID) -> Boolean,
    private val logInfo: (String) -> Unit,
    private val logWarning: (String) -> Unit,
    private val logSevere: (message: String, cause: Throwable) -> Unit,
) {

    private val listeners = CopyOnWriteArrayList<(UUID) -> Unit>()

    // The folders each world was loaded from since the server started, which can be anywhere
    private val folders = ConcurrentHashMap<UUID, Set<Path>>()

    // Worlds Hytale deletes instead of loading, as the server starts
    private val deletedAtStart = ConcurrentHashMap<UUID, Path>()

    @Volatile
    private var started = false

    // Those not finished yet. They never fail.
    private val checks = ConcurrentHashMap.newKeySet<CompletableFuture<Unit>>()

    /**
     * Call [listener] with each world that is permanently deleted, on a background thread.
     */
    fun onDeleted(listener: (UUID) -> Unit) {
        listeners.add(listener)
    }

    /**
     * [world]'s config was read from [folder].
     *
     * @param deletesAtStart whether Hytale deletes it as the server starts, instead of loading it
     */
    fun configLoaded(world: UUID, folder: Path, deletesAtStart: Boolean) {
        folders.merge(world, setOf(folder), Set<Path>::plus)
        if (deletesAtStart && !started) deletedAtStart[world] = folder
    }

    /**
     * The server has started, and is done deleting worlds.
     */
    fun allWorldsLoaded() {
        started = true
        val worlds = deletedAtStart.toMap()
        deletedAtStart.clear()
        worlds.forEach { (world, folder) -> track(folder, CompletableFuture.runAsync { check(world, folder) }) }
    }

    /**
     * [world], saved in [folder], is leaving memory.
     *
     * @param deletes whether Hytale is to delete its files afterwards
     * @param removal completes once it has left and any files are deleted: false if that was cancelled. Only asked
     * for if it [deletes].
     */
    fun removing(world: UUID, folder: Path, deletes: Boolean, removal: () -> CompletableFuture<Boolean>) {
        if (!deletes) return
        // Off the thread it completes on, which can be another world's
        track(folder, removal().thenAcceptAsync { removed -> if (removed) check(world, folder) })
    }

    /**
     * Wait up to [timeoutMs] for the worlds already being deleted, so listeners hear of them before they shut down.
     */
    fun finishChecks(timeoutMs: Long) {
        try {
            CompletableFuture.allOf(*checks.toTypedArray()).get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            logWarning("Stopped waiting for ${checks.size} worlds to be deleted, so their data may be kept")
        }
    }

    private fun track(folder: Path, work: CompletableFuture<Void>) {
        val check = work.handle { _, cause ->
            if (cause != null) logSevere("Deleting the world in $folder failed, so its data may be kept", cause)
        }
        checks += check
        check.whenComplete { _, _ -> checks -= check }
    }

    private fun check(world: UUID, folder: Path) {
        val doubt = reasonToKeep(world, folder)
        if (doubt != null) {
            logWarning("World $world was to be deleted from $folder, but what was saved for it is kept: $doubt")
            return
        }
        folders.remove(world)
        logInfo("World $world was deleted from $folder, so what was saved for it is deleted too")
        listeners.forEach { it(world) }
    }

    // Whatever goes wrong, there is no telling whether the world still exists
    @Suppress("TooGenericExceptionCaught")
    private fun reasonToKeep(world: UUID, folder: Path): String? = try {
        when {
            !isGone(folder) -> "its folder may still be there"
            !folders[world].orEmpty().all(::isGone) -> "another folder it was loaded from may still be there"
            isLoaded(world) -> "it is loaded from another folder"
            isSaved(world) -> "another folder holds a copy of it"
            // Looking through the folders takes a moment
            isLoaded(world) -> "it was just loaded from another folder"
            else -> null
        }
    } catch (e: Exception) {
        "not every world could be read ($e)"
    }

    // A folder that can't be read neither exists nor doesn't. Without its parent, a whole disk may be missing.
    private fun isGone(folder: Path): Boolean =
        Files.notExists(folder) && folder.parent?.let { Files.isDirectory(it) } == true
}
