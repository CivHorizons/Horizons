package net.civhorizons.horizons.groups.data

import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupInviteData
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.reinforcement.model.ReinforcementPermission
import org.junit.jupiter.api.Tag
import java.sql.Timestamp
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Tag("integration")
class GroupRepositoryTest {

    private val owner = UUID.randomUUID()
    private val member = UUID.randomUUID()
    private val invitee = UUID.randomUUID()

    private lateinit var writer: DatabaseWriter
    private lateinit var groups: DatabaseWriter.Channel<UUID, Group>
    private lateinit var invites: DatabaseWriter.Channel<UUID, InviteRecord>

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        groups = writer.register(GroupWriteDomain)
        invites = writer.register(GroupInviteWriteDomain)
    }

    private fun save(group: Group) {
        groups.enqueue(group.uuid, group.deepCopy())
        assertTrue(writer.flushOnce())
    }

    private fun load(uuid: UUID): Group = GroupRepository(TestDatabase.dataSource).loadAll().getValue(uuid)

    private fun <T> queryOne(sql: String, vararg params: Any?, read: (java.sql.ResultSet) -> T): T =
        TestDatabase.dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->
                params.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
                statement.executeQuery().use { rows ->
                    check(rows.next()) { "no row for $sql" }
                    read(rows)
                }
            }
        }

    private fun timestamps(table: String, where: String, vararg params: Any?): Pair<Timestamp, Timestamp> =
        queryOne("SELECT created_at, updated_at FROM $table WHERE $where", *params) {
            it.getTimestamp("created_at") to it.getTimestamp("updated_at")
        }

    /**
     * Bob, a member who joined through an invite.
     */
    private fun groupWithMember(): Group {
        val group = defaultGroup("Test", owner, "Alice")
        group.invites[member] = GroupInviteData(owner, "Bob")
        group.acceptInvite(member, "Bob")
        return group
    }

    @Test
    fun `round trips roles, members, invites and deletion`() {
        val group = groupWithMember()
        group.invite(owner, invitee, "Carol")
        group.createRole(owner, "Builder")
        val builder = group.roles.first { it.name == "Builder" }
        group.setRolePermission(owner, builder.uuid, ReinforcementPermission.REINFORCE, true)
        group.setRole(owner, member, builder.uuid)
        group.deleted = true
        val invite = group.invites.getValue(invitee)
        invites.enqueue(invite.id, InviteRecord(group.uuid, invitee, invite.copy()))
        save(group)

        val loaded = load(group.uuid)
        assertEquals("Test", loaded.name)
        assertTrue(loaded.deleted)
        assertEquals(group.roles.map { it.uuid to it.name }, loaded.roles.map { it.uuid to it.name })
        assertEquals(group.roles.map { it.kind }, loaded.roles.map { it.kind })
        assertEquals(setOf(ReinforcementPermission.REINFORCE.name), loaded.findRole(builder.uuid)!!.permissions)
        assertEquals("Builder", loaded.roleOf(member)!!.name)
        assertEquals(group.membership.getValue(member), loaded.membership.getValue(member))
        assertEquals(invite, loaded.invites.getValue(invitee))
    }

    @Test
    fun `saving again removes members and roles that are gone`() {
        val group = groupWithMember()
        group.createRole(owner, "Temporary")
        save(group)

        group.removeMember(owner, member)
        group.deleteRole(owner, group.roles.first { it.name == "Temporary" }.uuid)
        save(group)

        val loaded = load(group.uuid)
        assertEquals(setOf(owner), loaded.membership.keys)
        assertEquals(listOf("Owner", "Admin", "Member"), loaded.roles.map { it.name })
    }

    @Test
    fun `created_at survives saves and updated_at only moves on change`() {
        val group = groupWithMember()
        save(group)
        val admin = group.roles.first { it.name == "Admin" }
        val member = group.roles.first { it.name == "Member" }
        val groupBefore = timestamps("horizons_group", "id = ?", group.uuid)
        val adminBefore = timestamps("group_role", "id = ?", admin.uuid)
        val memberBefore = timestamps("group_role", "id = ?", member.uuid)

        group.renameRole(owner, admin.uuid, "Officer")
        save(group)

        assertEquals(groupBefore, timestamps("horizons_group", "id = ?", group.uuid))
        assertEquals(memberBefore, timestamps("group_role", "id = ?", member.uuid))
        val adminAfter = timestamps("group_role", "id = ?", admin.uuid)
        assertEquals(adminBefore.first, adminAfter.first)
        assertNotEquals(adminBefore.second, adminAfter.second)
    }

    @Test
    fun `member created_at is when they joined`() {
        val group = groupWithMember()
        val joinedAt = group.membership.getValue(member).joinedAt
        save(group)
        group.setRole(owner, member, group.roles.first { it.name == "Admin" }.uuid)
        save(group)

        val created = queryOne("SELECT created_at FROM group_member WHERE player_id = ?", member) {
            it.getTimestamp("created_at").time
        }
        assertEquals(joinedAt, created)
    }

    @Test
    fun `invites are logged with their outcome`() {
        val group = defaultGroup("Test", owner, "Alice")
        save(group)
        val accepted = GroupInviteData(owner, "Bob")
        val revoked = GroupInviteData(owner, "Carol")
        val reinvited = GroupInviteData(owner, "Carol")

        // Sent and accepted before a flush, and a revoke and re-invite to the same player in one batch
        invites.enqueue(accepted.id, InviteRecord(group.uuid, member, accepted, acceptedAt = 1_000L))
        invites.enqueue(revoked.id, InviteRecord(group.uuid, invitee, revoked))
        assertTrue(writer.flushOnce())
        invites.enqueue(revoked.id, InviteRecord(group.uuid, invitee, revoked, revokedAt = 2_000L, revokedBy = owner))
        invites.enqueue(reinvited.id, InviteRecord(group.uuid, invitee, reinvited))
        assertTrue(writer.flushOnce())

        assertEquals(1_000L, queryOne("SELECT accepted_at FROM group_invite WHERE id = ?", accepted.id) {
            it.getTimestamp("accepted_at").time
        })
        assertEquals(owner, queryOne("SELECT revoked_by FROM group_invite WHERE id = ?", revoked.id) {
            it.getObject("revoked_by", UUID::class.java)
        })
        assertNull(queryOne("SELECT accepted_at FROM group_invite WHERE id = ?", reinvited.id) {
            it.getTimestamp("accepted_at")
        })
        // Only the pending invite loads
        assertEquals(mapOf(invitee to reinvited), load(group.uuid).invites)
    }

    @Test
    fun `a superseded invite is logged and no longer loads`() {
        val group = defaultGroup("Test", owner, "Alice")
        save(group)
        val invite = GroupInviteData(owner, "Carol")
        invites.enqueue(invite.id, InviteRecord(group.uuid, invitee, invite))
        assertTrue(writer.flushOnce())
        invites.enqueue(invite.id, InviteRecord(group.uuid, invitee, invite, supersededAt = 3_000L))
        assertTrue(writer.flushOnce())

        assertEquals(3_000L, queryOne("SELECT superseded_at FROM group_invite WHERE id = ?", invite.id) {
            it.getTimestamp("superseded_at").time
        })
        assertEquals(emptyMap(), load(group.uuid).invites)
    }

    @Test
    fun `subgroups are written after their parents`() {
        val top = Group(name = "Icenia")
        val middle = Group(name = "Vault", parent = top.uuid)
        val bottom = Group(name = "Doors", parent = middle.uuid)
        val elsewhere = Group(name = "Roads", parent = UUID.randomUUID())
        val batch = listOf(bottom, elsewhere, middle, top).associateBy { it.uuid }

        val order = GroupWriteDomain.parentsFirst(batch)
        assertTrue(order.indexOf(top) < order.indexOf(middle))
        assertTrue(order.indexOf(middle) < order.indexOf(bottom))
    }

    @Test
    fun `a permission nobody registered stays granted`() {
        val group = defaultGroup("Test", owner, "Alice")
        val member = group.memberRole()!!
        member.permissions = setOf(ReinforcementPermission.ACCESS.name, "FROM_ANOTHER_MODULE")
        save(group)

        val loaded = load(group.uuid)
        assertEquals(member.permissions, loaded.memberRole()!!.permissions)
        loaded.renameRole(owner, member.uuid, "Citizen")
        save(loaded)

        assertEquals(member.permissions, load(group.uuid).memberRole()!!.permissions)
    }
}
