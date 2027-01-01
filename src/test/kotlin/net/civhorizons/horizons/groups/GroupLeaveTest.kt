package net.civhorizons.horizons.groups

import com.hypixel.hytale.event.EventBus
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.groups.data.GroupEventLog
import net.civhorizons.horizons.groups.data.GroupEventWriteDomain
import net.civhorizons.horizons.groups.data.GroupInviteWriteDomain
import net.civhorizons.horizons.groups.data.GroupRepository
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.data.PlayerGroupSettingsWriteDomain
import net.civhorizons.horizons.groups.model.CreateGroupResult
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupMembershipData
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.metrics.testMetrics
import org.junit.jupiter.api.Tag
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Leaving groups that have subgroups, or are one.
 */
@Tag("integration")
class GroupLeaveTest {

    private val alice = UUID.randomUUID()
    private val bob = UUID.randomUUID()

    private lateinit var writer: DatabaseWriter
    private lateinit var service: GroupsService

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        service = GroupsService(
            GroupRepository(TestDatabase.dataSource),
            writer.register(GroupWriteDomain),
            writer.register(GroupInviteWriteDomain),
            GroupEventLog(writer.register(GroupEventWriteDomain)),
            writer.register(PlayerGroupSettingsWriteDomain),
            EventBus(false),
        )
    }

    private fun top(name: String): Group =
        assertIs<CreateGroupResult.Created>(service.addGroup(defaultGroup(name, alice, "Alice"))).group

    private fun sub(parent: Group, name: String): Group =
        assertIs<CreateGroupResult.Created>(service.addGroup(Group(name = name, parent = parent.uuid))).group

    private fun Group.add(player: UUID, role: String) {
        membership[player] = GroupMembershipData(roles = setOf(roles.first { it.name == role }.uuid), username = "Bob")
    }

    @Test
    fun `leaving a group leaves every subgroup below it, and is saved`() {
        val icenia = top("Icenia").apply { add(bob, "Member") }
        val vault = sub(icenia, "Vault").apply { add(bob, "Admin") }
        val doors = sub(vault, "Doors").apply { add(bob, "Owner") }
        sub(icenia, "Roads")
        assertEquals(listOf(vault, doors), service.getSubgroupMemberships(bob, icenia))

        assertEquals(GroupActionResult.Success, service.leaveGroup(bob, icenia.uuid))

        assertTrue(service.getGroups(bob).isEmpty())
        assertTrue(writer.flushOnce())
        val saved = GroupRepository(TestDatabase.dataSource).loadAll()
        for (group in listOf(icenia, vault, doors)) assertFalse(bob in saved.getValue(group.uuid).membership)
        assertTrue(alice in saved.getValue(icenia.uuid).membership)
    }

    @Test
    fun `leaving a subgroup leaves the ones below it, not those beside it`() {
        val icenia = top("Icenia")
        val vault = sub(icenia, "Vault").apply { add(bob, "Member") }
        val doors = sub(vault, "Doors").apply { add(bob, "Admin") }
        val roads = sub(icenia, "Roads").apply { add(bob, "Member") }

        assertEquals(GroupActionResult.Success, service.leaveGroup(bob, vault.uuid))

        assertFalse(doors.isMember(bob))
        assertTrue(roads.isMember(bob))
    }

    @Test
    fun `a deleted subgroup is left too, so recovering it doesn't bring the player back`() {
        val icenia = top("Icenia").apply { add(bob, "Member") }
        val vault = sub(icenia, "Vault").apply { add(bob, "Admin") }
        assertEquals(GroupActionResult.Success, service.deleteGroup(alice, vault.uuid))
        assertTrue(service.getSubgroupMemberships(bob, icenia).isEmpty())

        assertEquals(GroupActionResult.Success, service.leaveGroup(bob, icenia.uuid))

        assertFalse(vault.isDirectMember(bob))
    }

    @Test
    fun `a subgroup can't be left while a parent grants it, even with a membership there`() {
        val icenia = top("Icenia").apply { add(bob, "Member") }
        val vault = sub(icenia, "Vault").apply { add(bob, "Admin") }
        val doors = sub(vault, "Doors")

        for (group in listOf(vault, doors)) {
            // The highest one: leaving Vault wouldn't get them out of Doors
            assertSame(icenia, group.groupToLeave(bob))
            assertEquals(GroupActionResult.Error.MEMBER_THROUGH_PARENT, service.leaveGroup(bob, group.uuid))
        }
        assertTrue(vault.isDirectMember(bob))
    }

    @Test
    fun `a subgroup's only owner can leave it, as the top-level group's still own it`() {
        val icenia = top("Icenia")
        val vault = sub(icenia, "Vault").apply { add(bob, "Owner") }

        assertEquals(GroupActionResult.Success, service.leaveGroup(bob, vault.uuid))
        assertEquals("Owner", vault.roleOf(alice)?.name)
    }

    @Test
    fun `the last owner keeps their subgroup memberships when they can't leave`() {
        val icenia = top("Icenia").apply { add(bob, "Admin") }
        // Owner here too, but that isn't an Owner of Icenia
        val vault = sub(icenia, "Vault").apply { add(bob, "Owner"); add(alice, "Owner") }

        assertEquals(GroupActionResult.Error.LAST_OWNER, service.leaveGroup(alice, icenia.uuid))
        assertTrue(vault.isDirectMember(alice))
    }

    @Test
    fun `an outsider is told the group doesn't exist`() {
        val icenia = top("Icenia")

        assertNull(icenia.groupToLeave(bob))
        assertEquals(GroupActionResult.Error.NOT_FOUND, service.leaveGroup(bob, icenia.uuid))
    }
}
