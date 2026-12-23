package net.civhorizons.horizons.world.pregeneration

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.chunk.ChunkFlag
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags
import net.civhorizons.horizons.world.WorldModule
import java.util.concurrent.CompletableFuture

/**
 * One pregeneration of [world], from the first column to the check that all were saved.
 *
 * Except for what is volatile, only used on the world's thread.
 */
class PregenerationRun(val world: World, val radius: Int, @Volatile var paused: Boolean) {

    enum class Waiting { SLOW_TICKS, MEMORY }

    private class Request(val index: Long, val column: CompletableFuture<Ref<ChunkStore>>)

    // Null while the saved columns are being looked up
    @Volatile
    var queue: PregenerationQueue? = null

    // Why no more columns are being requested, when it isn't paused
    @Volatile
    var waiting: Waiting? = null

    // Everything has been requested and saved, and the world is being checked for it
    @Volatile
    var checking = false

    private val inFlight = mutableListOf<Request>()

    var failuresInARow = 0
        private set

    /**
     * Requests columns until [limit] are being generated or waiting to be saved.
     */
    fun request(queue: PregenerationQueue, limit: Int) {
        while (inFlight.size < limit) {
            val index = queue.next() ?: return
            inFlight += Request(index, world.chunkStore.getChunkReferenceAsync(index, GetChunkFlags.NONE))
        }
    }

    /**
     * Counts the requested columns that have been saved or have failed.
     */
    fun settle(queue: PregenerationQueue, store: Store<ChunkStore>) {
        inFlight.removeIf { request ->
            val column = request.column
            when {
                !column.isDone -> false
                column.isCompletedExceptionally || column.join() == null -> {
                    fail(queue, request.index, if (column.isCompletedExceptionally) column.exceptionNow() else null)
                    true
                }
                isSaved(column.join(), store) -> {
                    failuresInARow = 0
                    queue.generated()
                    true
                }
                else -> false
            }
        }
    }

    fun isFinished(queue: PregenerationQueue): Boolean = inFlight.isEmpty() && queue.isEmpty()

    fun resetFailuresInARow() {
        failuresInARow = 0
    }

    private fun fail(queue: PregenerationQueue, index: Long, cause: Throwable?) {
        failuresInARow++
        queue.failed()
        WorldModule.LOGGER.atWarning().withCause(cause).log(
            "Could not pregenerate chunk ${ChunkUtil.xOfChunkIndex(index)}, ${ChunkUtil.zOfChunkIndex(index)}",
        )
    }

    // Hytale only unloads a column once it is saved
    private fun isSaved(column: Ref<ChunkStore>, store: Store<ChunkStore>): Boolean {
        val chunk = if (column.isValid) store.getComponent(column, WorldChunk.getComponentType()) else null
        return chunk == null || chunk.`is`(ChunkFlag.ON_DISK) && !chunk.needsSaving && !chunk.isSaving
    }
}
