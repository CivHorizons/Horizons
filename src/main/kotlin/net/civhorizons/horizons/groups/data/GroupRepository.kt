package net.civhorizons.horizons.groups.data

import net.civhorizons.horizons.database.sql.batch
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.sql.textArray
import net.civhorizons.horizons.database.sql.uuid
import net.civhorizons.horizons.database.sql.uuidOrNull
import net.civhorizons.horizons.database.writer.WriteDomain
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupInviteData
import net.civhorizons.horizons.groups.model.Group.GroupMembershipData
import net.civhorizons.horizons.groups.model.Group.GroupRole
import net.civhorizons.horizons.groups.model.PlayerGroupSettings
import java.sql.Connection
import java.sql.Timestamp
import java.util.EnumMap
import java.util.UUID
import javax.sql.DataSource

class GroupRepository(private val dataSource: DataSource) {

    /**
     * Every group, including deleted ones, keyed by UUID, with their pending invites.
     */
    fun loadAll(): Map<UUID, Group> = dataSource.connection.use { connection ->
        val groups = LinkedHashMap<UUID, Group>()
        connection.query("SELECT id, name, parent_id, deleted FROM horizons_group") { row ->
            val id = row.uuid("id")
            groups[id] = Group(
                uuid = id,
                name = row.getString("name"),
                parent = row.uuidOrNull("parent_id"),
                deleted = row.getBoolean("deleted"),
            )
        }

        val roles = HashMap<UUID, MutableList<GroupRole>>()
        val rolesSql = "SELECT id, group_id, name, kind, permissions FROM group_role ORDER BY group_id, rank"
        connection.query(rolesSql) { row ->
            roles.getOrPut(row.uuid("group_id")) { mutableListOf() } += GroupRole(
                uuid = row.uuid("id"),
                name = row.getString("name"),
                permissions = permissionsOf(row.textArray("permissions")),
                kind = GroupRole.Kind.valueOf(row.getString("kind")),
            )
        }
        roles.forEach { (group, list) -> groups[group]?.roles = list.toTypedArray() }

        connection.query("SELECT group_id, player_id, role_id, username, created_at FROM group_member") { row ->
            groups[row.uuid("group_id")]?.membership?.put(
                row.uuid("player_id"),
                GroupMembershipData(
                    roles = setOf(row.uuid("role_id")),
                    username = row.getString("username"),
                    joinedAt = row.getTimestamp("created_at").time,
                ),
            )
        }

        connection.query(
            """
            SELECT id, group_id, player_id, inviter_id, username, created_at FROM group_invite
            WHERE accepted_at IS NULL AND declined_at IS NULL AND revoked_at IS NULL AND superseded_at IS NULL
            """.trimIndent(),
        ) { row ->
            groups[row.uuid("group_id")]?.invites?.put(
                row.uuid("player_id"),
                GroupInviteData(
                    inviter = row.uuid("inviter_id"),
                    username = row.getString("username"),
                    id = row.uuid("id"),
                    createdAt = row.getTimestamp("created_at").time,
                ),
            )
        }
        groups
    }

    /**
     * The settings of every player who has changed any, for each of their groups.
     */
    fun loadSettings(): Map<PlayerGroupSettings.Key, PlayerGroupSettings> = dataSource.connection.use { connection ->
        val result = HashMap<PlayerGroupSettings.Key, PlayerGroupSettings>()
        connection.query(
            "SELECT player_id, group_id, alerts_muted, hidden_on_map FROM group_player_settings",
        ) { row ->
            result[PlayerGroupSettings.Key(row.uuid("player_id"), row.uuid("group_id"))] = PlayerGroupSettings(
                alertsMuted = row.getBoolean("alerts_muted"),
                hiddenOnMap = row.getBoolean("hidden_on_map"),
            )
        }
        result
    }

    companion object {
        /**
         * Granted permissions by name. Names no longer in [GroupRole.Permission] are dropped.
         */
        fun permissionsOf(names: Array<String>): Map<GroupRole.Permission, Boolean> =
            EnumMap<GroupRole.Permission, Boolean>(GroupRole.Permission::class.java).apply {
                names.forEach { name ->
                    GroupRole.Permission.entries.firstOrNull { it.name == name }?.let { put(it, true) }
                }
            }
    }
}

/**
 * Saves group snapshots: the group, its roles, and its members. Rows are upserted, so `created_at` survives, and
 * `updated_at` only moves when something actually changed. Roles and members missing from the snapshot are deleted.
 * Invites are saved separately, by [GroupInviteWriteDomain], since they're kept as a log.
 *
 * Register it before any domain that references groups.
 */
object GroupWriteDomain : WriteDomain<UUID, Group> {
    override val name = "groups"

    override fun flush(connection: Connection, batch: Map<UUID, Group>) {
        val groups = parentsFirst(batch)
        connection.batch(
            """
            INSERT INTO horizons_group AS g (id, name, parent_id, deleted) VALUES (?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE SET
                name = excluded.name, parent_id = excluded.parent_id, deleted = excluded.deleted, updated_at = now()
            WHERE (g.name, g.parent_id, g.deleted)
                IS DISTINCT FROM (excluded.name, excluded.parent_id, excluded.deleted)
            """.trimIndent(),
            groups,
        ) { arrayOf<Any?>(it.uuid, it.name, it.parent, it.deleted) }

        upsertRoles(connection, groups)
        upsertMembers(connection, groups)

        // Members first, since they reference roles
        connection.batch(
            "DELETE FROM group_member WHERE group_id = ? AND NOT (player_id = ANY(?))",
            groups,
        ) { group ->
            arrayOf<Any?>(group.uuid, connection.createArrayOf("uuid", group.membership.keys.toTypedArray()))
        }
        connection.batch(
            "DELETE FROM group_role WHERE group_id = ? AND NOT (id = ANY(?))",
            groups,
        ) { group ->
            arrayOf<Any?>(group.uuid, connection.createArrayOf("uuid", group.roles.map { it.uuid }.toTypedArray()))
        }
    }

    /**
     * The groups in [batch], each after its parent when both are in it, since a subgroup references its parent.
     */
    internal fun parentsFirst(batch: Map<UUID, Group>): List<Group> {
        fun depthInBatch(group: Group): Int {
            var depth = 0
            var parent = group.parent?.let(batch::get)
            while (parent != null && depth < batch.size) {
                depth++
                parent = parent.parent?.let(batch::get)
            }
            return depth
        }
        return batch.values.sortedBy(::depthInBatch)
    }

    private fun upsertRoles(connection: Connection, groups: Collection<Group>) {
        val roles = groups.flatMap { group -> group.roles.mapIndexed { rank, role -> Triple(group, rank, role) } }
        connection.batch(
            """
            INSERT INTO group_role AS r (id, group_id, name, kind, rank, permissions) VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE SET
                name = excluded.name, kind = excluded.kind, rank = excluded.rank,
                permissions = excluded.permissions, updated_at = now()
            WHERE (r.name, r.kind, r.rank, r.permissions)
                IS DISTINCT FROM (excluded.name, excluded.kind, excluded.rank, excluded.permissions)
            """.trimIndent(),
            roles,
        ) { (group, rank, role) ->
            // Sorted, so the same permissions always compare equal
            val granted = role.permissions.filterValues { it }.keys.map { it.name }.sorted().toTypedArray()
            val permissions = connection.createArrayOf("text", granted)
            arrayOf<Any?>(role.uuid, group.uuid, role.name, role.kind.name, rank, permissions)
        }
    }

    private fun upsertMembers(connection: Connection, groups: Collection<Group>) {
        val members = groups.flatMap { group ->
            // Snapshots hold each member's one role, already resolved against the tree's roles. See Group.deepCopy.
            group.membership.mapNotNull { (player, data) ->
                val role = data.roles.firstOrNull() ?: return@mapNotNull null
                arrayOf<Any?>(group.uuid, player, role, data.username, Timestamp(data.joinedAt))
            }
        }
        // created_at follows the snapshot, so someone who left and rejoined between saves gets their new join time
        connection.batch(
            """
            INSERT INTO group_member (group_id, player_id, role_id, username, created_at) VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (group_id, player_id) DO UPDATE SET
                role_id = excluded.role_id, username = excluded.username, created_at = excluded.created_at
            """.trimIndent(),
            members,
        ) { it }
    }
}

/**
 * One invite in the log, in its latest state. At most one of [acceptedAt], [declinedAt], [revokedAt], and
 * [supersededAt] is set; none means it's still pending. Times are epoch milliseconds.
 */
data class InviteRecord(
    val group: UUID,
    val player: UUID,
    val invite: GroupInviteData,
    val acceptedAt: Long? = null,
    val declinedAt: Long? = null,
    val revokedAt: Long? = null,
    val revokedBy: UUID? = null,
    /**
     * When the player joined a parent group, which already gives them this one.
     */
    val supersededAt: Long? = null,
) {
    val isPending: Boolean get() = acceptedAt == null && declinedAt == null && revokedAt == null && supersededAt == null
}

/**
 * Saves the invite log, keyed by invite id. An invite sent and answered between two flushes is still logged, in
 * its final state.
 *
 * Register it after [GroupWriteDomain], since invites reference groups.
 */
object GroupInviteWriteDomain : WriteDomain<UUID, InviteRecord> {
    override val name = "group invites"

    override fun flush(connection: Connection, batch: Map<UUID, InviteRecord>) {
        connection.batch(
            """
            INSERT INTO group_invite (
                id, group_id, player_id, inviter_id, username, created_at,
                accepted_at, declined_at, revoked_at, revoked_by, superseded_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE SET
                accepted_at = excluded.accepted_at, declined_at = excluded.declined_at,
                revoked_at = excluded.revoked_at, revoked_by = excluded.revoked_by,
                superseded_at = excluded.superseded_at
            """.trimIndent(),
            // Closed invites first: a player re-invited in the same batch must not briefly hold two pending invites
            batch.values.sortedBy { it.isPending },
        ) { record ->
            val invite = record.invite
            arrayOf<Any?>(
                invite.id, record.group, record.player, invite.inviter, invite.username, Timestamp(invite.createdAt),
                record.acceptedAt?.let(::Timestamp), record.declinedAt?.let(::Timestamp),
                record.revokedAt?.let(::Timestamp), record.revokedBy, record.supersededAt?.let(::Timestamp),
            )
        }
    }
}

/**
 * Saves players' settings for their groups.
 *
 * Register it after [GroupWriteDomain], since settings reference groups.
 */
object PlayerGroupSettingsWriteDomain : WriteDomain<PlayerGroupSettings.Key, PlayerGroupSettings> {
    override val name = "player group settings"

    override fun flush(connection: Connection, batch: Map<PlayerGroupSettings.Key, PlayerGroupSettings>) {
        connection.batch(
            """
            INSERT INTO group_player_settings (player_id, group_id, alerts_muted, hidden_on_map) VALUES (?, ?, ?, ?)
            ON CONFLICT (player_id, group_id) DO UPDATE SET
                alerts_muted = excluded.alerts_muted, hidden_on_map = excluded.hidden_on_map
            """.trimIndent(),
            batch.entries,
        ) { (key, settings) ->
            arrayOf<Any?>(key.player, key.group, settings.alertsMuted, settings.hiddenOnMap)
        }
    }
}
