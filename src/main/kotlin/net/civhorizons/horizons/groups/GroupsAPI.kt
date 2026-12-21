package net.civhorizons.horizons.groups

import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.database.DatabaseWriter
import net.civhorizons.horizons.groups.Group.GroupRole.Permission
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

// The single entry point other modules use for groups, so it intentionally carries every operation.
@Suppress("TooManyFunctions")
class GroupsAPI(
    private val repository: GroupRepository,
    private val writes: DatabaseWriter.Channel<UUID, Group>,
    private val inviteLog: DatabaseWriter.Channel<UUID, InviteRecord>,
) {

    /**
     * Every group in the universe, keyed by UUID, including deleted ones. This is the live copy: changes are
     * saved to the database in the background.
     */
    private val groups = ConcurrentHashMap<UUID, Group>()

    /**
     * Held while claiming a group name, so two worlds can't take the same name at once.
     */
    private val nameLock = ReentrantLock()

    /**
     * Load every group from the database. Called once while the module sets up.
     */
    fun load() {
        groups.putAll(repository.loadAll())
    }

    /**
     * Get a single group by UUID, even if it is deleted. Use this to resolve what a group owns, such as
     * reinforcements, and check [Group.deleted] before letting anyone act through it.
     */
    fun getGroup(uuid: UUID): Group? {
        return groups[uuid]
    }

    /**
     * Get a group players can still interact with: one that isn't deleted.
     */
    fun getActiveGroup(uuid: UUID): Group? = getGroup(uuid)?.takeUnless { it.deleted }

    /**
     * Get an active group only if the player is on it. Group-scoped actions treat
     * "not a member" the same as "doesn't exist" so UUIDs can't be probed.
     */
    fun getMemberGroup(player: PlayerRef, groupUuid: UUID): Group? =
        getActiveGroup(groupUuid)?.takeIf { it.isMember(player.uuid) }

    /**
     * Get every group in the universe, including deleted ones.
     *
     * Groups are already loaded when the module starts.
     */
    fun getGroups(): Map<UUID, Group> {
        return groups
    }

    /**
     * Only get active Groups a player is on
     */
    fun getGroups(player: PlayerRef): Map<UUID, Group> = getGroups(player.uuid)

    /**
     * Only get active Groups a player is on
     */
    fun getGroups(player: UUID): Map<UUID, Group> {
        return getGroups().filterValues { !it.deleted && it.isMember(player) }
    }

    /**
     * Active groups the player has a pending invite to
     */
    fun getInvitesFor(player: PlayerRef): Map<UUID, Group> {
        return getGroups().filterValues { !it.deleted && it.invites.containsKey(player.uuid) }
    }

    /**
     * Add a new group and save it, or update an existing one.
     * Matching is done via the group's UUID.
     *
     * ```kotlin
     * // Update an existing group
     * group.name = "Updated Group Name"
     * groupsApi.createOrUpdateGroup(group)
     * ```
     */
    fun createOrUpdateGroup(group: Group): Group {
        synchronized(group) {
            groups[group.uuid] = group
            save(group)
        }
        return group
    }

    /**
     * Create a new group with the default roles, Owner, Admin and Member, and the player as Owner.
     *
     * Fails if the name is invalid (see [Group.validateGroupName]) or another active group has it.
     */
    fun createNewGroup(playerRef: PlayerRef, name: String): CreateGroupResult =
        createNewGroup(playerRef.uuid, playerRef.username, name)

    fun createNewGroup(creator: UUID, creatorName: String, name: String): CreateGroupResult {
        val validName = Group.validateGroupName(name)
            ?: return CreateGroupResult.Failed(GroupActionResult.Error.INVALID_NAME)

        return nameLock.withLock {
            if (isNameTaken(validName)) {
                CreateGroupResult.Failed(GroupActionResult.Error.NAME_TAKEN)
            } else {
                CreateGroupResult.Created(createOrUpdateGroup(Group.createDefault(validName, creator, creatorName)))
            }
        }
    }

    /**
     * True if an active group is called [name], ignoring case. Deleted groups don't keep their name.
     */
    fun isNameTaken(name: String): Boolean {
        val key = name.trim().lowercase()
        return groups.values.any { !it.deleted && it.name.lowercase() == key }
    }

    fun invitePlayer(actor: PlayerRef, groupUuid: UUID, target: PlayerRef): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        val result = mutate(group) {
            group.invite(actor.uuid, target.uuid, target.username).also {
                if (it == GroupActionResult.Success) logInvite(group, target.uuid)
            }
        }

        if (result == GroupActionResult.Success) {
            target.sendMessage(groupsTranslation("invite.received").param("name", group.name))
        }
        return result
    }

    fun acceptInvite(player: PlayerRef, groupUuid: UUID): GroupActionResult {
        val group = getActiveGroup(groupUuid) ?: return GroupActionResult.Error.NOT_INVITED
        return mutate(group) {
            closeInvite(group, player.uuid, { group.acceptInvite(player.uuid, player.username) }) {
                it.copy(acceptedAt = System.currentTimeMillis())
            }
        }
    }

    fun declineInvite(player: PlayerRef, groupUuid: UUID): GroupActionResult {
        val group = getActiveGroup(groupUuid) ?: return GroupActionResult.Error.NOT_INVITED
        return mutate(group) {
            closeInvite(group, player.uuid, { group.declineInvite(player.uuid) }) {
                it.copy(declinedAt = System.currentTimeMillis())
            }
        }
    }

    fun revokeInvite(actor: PlayerRef, groupUuid: UUID, target: UUID): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) {
            closeInvite(group, target, { group.revokeInvite(actor.uuid, target) }) {
                it.copy(revokedAt = System.currentTimeMillis(), revokedBy = actor.uuid)
            }
        }
    }

    fun removeMember(actor: PlayerRef, groupUuid: UUID, target: UUID): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) { group.removeMember(actor.uuid, target) }
    }

    fun setMemberRole(
                actor: PlayerRef,
        groupUuid: UUID,
        target: UUID,
        role: UUID,
    ): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) { group.setRole(actor.uuid, target, role) }
    }

    fun createRole(actor: PlayerRef, groupUuid: UUID, name: String): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) { group.createRole(actor.uuid, name) }
    }

    fun renameRole(
                actor: PlayerRef,
        groupUuid: UUID,
        role: UUID,
        name: String,
    ): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) { group.renameRole(actor.uuid, role, name) }
    }

    fun setRolePermission(
                actor: PlayerRef,
        groupUuid: UUID,
        role: UUID,
        permission: Permission,
        granted: Boolean,
    ): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) { group.setRolePermission(actor.uuid, role, permission, granted) }
    }

    fun moveRole(actor: PlayerRef, groupUuid: UUID, role: UUID, up: Boolean): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) { group.moveRole(actor.uuid, role, up) }
    }

    fun deleteRole(actor: PlayerRef, groupUuid: UUID, role: UUID): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) { group.deleteRole(actor.uuid, role) }
    }

    /**
     * Mark a group deleted. It stays loaded so whatever it owns keeps resolving, but nobody can interact with it.
     * See [Group.deleted].
     */
    fun deleteGroup(actor: PlayerRef, groupUuid: UUID): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) {
            group.canDelete(actor.uuid).also { if (it == GroupActionResult.Success) group.deleted = true }
        }
    }

    /**
     * Store the player's current username on every group they belong to, so offline members display by name.
     */
    fun refreshUsername(player: PlayerRef) {
        getGroups(player).values
            .filter { it.membership[player.uuid]?.username != player.username }
            .forEach { group ->
                mutate(group) {
                    val membership = group.membership[player.uuid] ?: return@mutate GroupActionResult.Error.NOT_MEMBER
                    group.membership[player.uuid] = membership.copy(username = player.username)
                    GroupActionResult.Success
                }
            }
    }

    /**
     * Apply [change] to the group while holding its lock, then save it if the change succeeded. Another world
     * may have deleted or replaced the group since it was looked up, so those groups aren't changed.
     */
    private fun mutate(
        group: Group,
        change: () -> GroupActionResult,
    ): GroupActionResult = synchronized(group) {
        if (group.deleted || groups[group.uuid] !== group) return GroupActionResult.Error.NOT_FOUND

        change().also { if (it == GroupActionResult.Success) save(group) }
    }

    /**
     * Log [player]'s new pending invite to [group]. Call while holding the group's lock.
     */
    private fun logInvite(group: Group, player: UUID) {
        val invite = group.invites[player] ?: return
        inviteLog.enqueue(invite.id, InviteRecord(group.uuid, player, invite.copy()))
    }

    /**
     * Run [change], which answers or withdraws [player]'s invite to [group], and log how it ended if it succeeded.
     * Call while holding the group's lock.
     */
    private fun closeInvite(
        group: Group,
        player: UUID,
        change: () -> GroupActionResult,
        outcome: (InviteRecord) -> InviteRecord,
    ): GroupActionResult {
        val invite = group.invites[player]
        return change().also { result ->
            if (result == GroupActionResult.Success && invite != null) {
                inviteLog.enqueue(invite.id, outcome(InviteRecord(group.uuid, player, invite.copy())))
            }
        }
    }

    /**
     * Queue a snapshot of [group] for the database. Call while holding its lock, so the snapshot is consistent.
     */
    private fun save(group: Group) {
        writes.enqueue(group.uuid, group.deepCopy())
    }
}
