package net.civhorizons.horizons.database.writer

import net.civhorizons.horizons.database.sql.batch
import java.sql.Connection
import java.util.UUID

/**
 * Deletes the rows of deleted worlds from [table], keyed by world.
 *
 * Register it after the domains that write to [table], so changes to the world still pending are saved first and then
 * deleted with the rest.
 */
class DeletedWorldDomain(private val table: String) : WriteDomain<UUID, Unit> {
    override val name = "$table of deleted worlds"

    override fun flush(connection: Connection, batch: Map<UUID, Unit>) =
        connection.batch("DELETE FROM $table WHERE world_id = ?", batch.keys) { arrayOf<Any?>(it) }
}
