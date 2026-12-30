package net.civhorizons.horizons.groups.data

import net.civhorizons.horizons.database.sql.batch
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.database.writer.WriteDomain
import net.civhorizons.horizons.groups.model.Group
import java.sql.Connection
import java.sql.Timestamp
import java.util.UUID

/**
 * A change to a group or its members.
 *
 * @param at epoch milliseconds
 * @param member the member it happened to, or null if it was the group itself
 */
data class GroupEvent(
    val group: UUID,
    val kind: Kind,
    val actor: UUID,
    val member: Member? = null,
    val id: UUID = UUID.randomUUID(),
    val at: Long = System.currentTimeMillis(),
) {
    /**
     * @param previousRole name of the role they had before, or null if they are new
     * @param role name of the role they have since, or null if they lost their membership
     * @param direct whether they have a membership of their own on the group since, rather than none or only one
     * through a parent
     */
    data class Member(
        val player: UUID,
        val username: String,
        val previousRole: String?,
        val role: String?,
        val direct: Boolean,
    )

    enum class Kind {
        JOINED,
        LEFT,
        REMOVED,

        /**
         * Their membership ended because they now belong through a parent group.
         */
        SUPERSEDED,
        ROLE_CHANGED,
        DELETED,
    }
}

/**
 * Records what happens to groups and their members. Call while holding the group's lock.
 */
class GroupEventLog(private val writes: DatabaseWriter.Channel<UUID, GroupEvent>) {

    /**
     * [player] has just joined [group].
     */
    fun joined(group: Group, player: UUID) {
        val member = GroupEvent.Member(player, group.memberName(player), null, group.directRoleOf(player)?.name, true)
        record(GroupEvent(group.uuid, GroupEvent.Kind.JOINED, player, member))
    }

    /**
     * Run [change], which ends [player]'s own membership on [group], and record it as [kind] if they had one and it
     * is gone.
     */
    fun <T> ending(kind: GroupEvent.Kind, group: Group, actor: UUID, player: UUID, change: () -> T): T {
        if (!group.isDirectMember(player)) return change()
        val member = GroupEvent.Member(player, group.memberName(player), group.directRoleOf(player)?.name, null, false)
        return change().also {
            if (!group.isDirectMember(player)) record(GroupEvent(group.uuid, kind, actor, member))
        }
    }

    /**
     * Run [change], which may change the roles that [players] have on each group, and record those it did. On a
     * subgroup that can also give them a membership of their own, or end it.
     */
    fun <T> changingRoles(players: Map<Group, Collection<UUID>>, actor: UUID, change: () -> T): T {
        val before = players.flatMap { (group, members) ->
            members.map { Triple(group, it, group.roleOf(it) to group.isDirectMember(it)) }
        }
        return change().also {
            for ((group, player, was) in before) {
                val (previous, wasDirect) = was
                val role = group.roleOf(player)
                val direct = group.isDirectMember(player)
                if (role?.uuid == previous?.uuid && direct == wasDirect) continue
                val member = GroupEvent.Member(player, group.memberName(player), previous?.name, role?.name, direct)
                record(GroupEvent(group.uuid, GroupEvent.Kind.ROLE_CHANGED, actor, member))
            }
        }
    }

    fun deleted(group: Group, actor: UUID) = record(GroupEvent(group.uuid, GroupEvent.Kind.DELETED, actor))

    private fun record(event: GroupEvent) = writes.enqueue(event.id, event)
}

/**
 * Saves group events, keyed by id.
 *
 * Register it after [GroupWriteDomain], since events reference groups.
 */
object GroupEventWriteDomain : WriteDomain<UUID, GroupEvent> {
    override val name = "group events"

    override fun flush(connection: Connection, batch: Map<UUID, GroupEvent>) {
        connection.batch(
            """
            INSERT INTO group_event
                (id, group_id, kind, at, actor_id, player_id, username, previous_role, role, is_member)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO NOTHING
            """.trimIndent(),
            batch.values,
        ) { event ->
            val member = event.member
            arrayOf<Any?>(
                event.id, event.group, event.kind.name, Timestamp(event.at), event.actor,
                member?.player, member?.username, member?.previousRole, member?.role, member?.direct,
            )
        }
    }
}
