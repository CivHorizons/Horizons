package net.civhorizons.horizons.database.sql

import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.util.UUID

/**
 * Run [sql] with [bind] setting its parameters, and call [onRow] for each row.
 */
fun Connection.query(sql: String, bind: (PreparedStatement) -> Unit = {}, onRow: (ResultSet) -> Unit) {
    prepareStatement(sql).use { statement ->
        bind(statement)
        statement.executeQuery().use { rows -> while (rows.next()) onRow(rows) }
    }
}

fun ResultSet.uuid(column: String): UUID = getObject(column, UUID::class.java)

fun ResultSet.uuidOrNull(column: String): UUID? = getObject(column, UUID::class.java)

@Suppress("UNCHECKED_CAST")
fun ResultSet.textArray(column: String): Array<String> = (getArray(column)?.array as? Array<String>) ?: emptyArray()

/**
 * Set every parameter in order, starting at the first.
 */
fun PreparedStatement.bind(vararg values: Any?) {
    values.forEachIndexed { index, value -> setObject(index + 1, value) }
}

/**
 * Add one batch entry per item, bound by [values], and run the batch. Does nothing for no items.
 */
fun <T> Connection.batch(sql: String, items: Iterable<T>, values: (T) -> Array<Any?>) {
    if (items.none()) return
    prepareStatement(sql).use { statement ->
        items.forEach {
            statement.bind(*values(it))
            statement.addBatch()
        }
        statement.executeBatch()
    }
}
