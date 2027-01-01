package net.civhorizons.horizons.groups

import com.hypixel.hytale.event.IEventBus
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.groups.data.GroupEvent
import net.civhorizons.horizons.groups.data.GroupEventLog
import net.civhorizons.horizons.groups.data.GroupRepository
import net.civhorizons.horizons.groups.data.InviteRecord
import net.civhorizons.horizons.groups.event.PlayerJoinGroupEvent
import net.civhorizons.horizons.groups.model.CreateGroupResult
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.groups.model.GroupPermission
import net.civhorizons.horizons.groups.model.MovePreview
import net.civhorizons.horizons.groups.model.PermissionRegistry
import net.civhorizons.horizons.groups.model.PlayerGroupSettings
import net.civhorizons.horizons.groups.model.RolePermission
import net.civhorizons.horizons.groups.ui.groupsTranslation
import net.civhorizons.horizons.util.fireEvent
import net.civhorizons.horizons.util.notify
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

// The single entry point other modules use for groups, so it intentionally carries every operation.
@Suppress("TooManyFunctions")
class GroupsService(
    private val repository: GroupRepository,
    private val writes: DatabaseWriter.Channel<UUID, Group>,
    private val inviteLog: DatabaseWriter.Channel<UUID, InviteRecord>,
    private val events: GroupEventLog,
    private val settingsWrites: DatabaseWriter.Channel<PlayerGroupSettings.Key, PlayerGroupSettings>,
    private val eventBus: IEventBus,
    /**
     * How many levels of subgroups a top-level group can have below it. See [GroupsConfig.maxSubgroupDepth].
     */
    val maxSubgroupDepth: Int = GroupsConfig.DEFAULT_MAX_SUBGROUP_DEPTH,
    /**
     * How many top-level groups a player can own before they can't create more. See [GroupsConfig.maxTopLevelGroups].
     */
    val maxTopLevelGroups: Int = GroupsConfig.DEFAULT_MAX_TOP_LEVEL_GROUPS,
) {

    /**
     * What roles can grant. Each module registers its own permissions here.
     */
    val permissions = PermissionRegistry()

    /**
     * Every group in the universe, keyed by UUID, including deleted ones. This is the live copy: changes are
     * saved to the database in the background.
     */
    private val groups = ConcurrentHashMap<UUID, Group>()

    /**
     * The UUID of every active group, by its parent and its name in lower case. Names are claimed here
     * atomically, so two worlds can't give the same name to two siblings at once.
     */
    private val activeNames = ConcurrentHashMap<NameKey, UUID>()

    /**
     * Held while creating a top-level group, so a player can't pass the limit with two creations at once.
     */
    private val creationLock = Any()

    /**
     * The settings of every player who has changed any, for each of their groups.
     */
    private val settings = ConcurrentHashMap<PlayerGroupSettings.Key, PlayerGroupSettings>()

    private val changes = AtomicLong()

    /**
     * Goes up after every change to any group or player's settings, so results worked out from them can be kept until
     * then.
     */
    val revision: Long get() = changes.get()

    /**
     * Load every group from the database. Called once while the module sets up.
     */
    fun load() {
        groups.putAll(repository.loadAll())
        settings.putAll(repository.loadSettings())
        groups.values.forEach { group -> group.parentGroup = group.parent?.let(groups::get) }
        groups.values.filterNot { it.deleted }.forEach { activeNames[NameKey.of(it)] = it.uuid }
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
    fun getMemberGroup(player: PlayerRef, groupUuid: UUID): Group? = getMemberGroup(player.uuid, groupUuid)

    fun getMemberGroup(player: UUID, groupUuid: UUID): Group? =
        getActiveGroup(groupUuid)?.takeIf { it.isMember(player) }

    /**
     * Get every group in the universe, including deleted ones.
     *
     * Groups are already loaded when the module starts.
     */
    fun getGroups(): Map<UUID, Group> {
        return groups
    }

    /**
     * Active groups a player is on, directly or through a parent
     */
    fun getGroups(player: PlayerRef): Map<UUID, Group> = getGroups(player.uuid)

    /**
     * Active groups a player is on, directly or through a parent
     */
    fun getGroups(player: UUID): Map<UUID, Group> {
        return getGroups().filterValues { !it.deleted && it.isMember(player) }
    }

    /**
     * Everyone [viewer] may see on the map and compass: the members of each active group where their role has See
     * Members on Map, including those who belong through a parent, but not those who chose to be hidden from it.
     */
    fun getMembersSeenBy(viewer: UUID): Set<UUID> = groups.values
        .filter { !it.deleted && it.hasPermission(viewer, GroupPermission.SEE_MEMBERS_ON_MAP) }
        .flatMapTo(HashSet()) { group -> group.members.filter { mapOptOutSource(it, group) == null } }

    /**
     * The group, [group] or a parent, that [player] chose to be hidden from on the map, or null if they show there. A
     * choice covers the subgroups too, as a parent's members would otherwise still see the player through those. It
     * only counts while they belong to the group they made it on, since they can't change it otherwise.
     */
    fun mapOptOutSource(player: UUID, group: Group): Group? =
        group.lineage.firstOrNull { getSettings(player, it.uuid).hiddenOnMap && it.isMember(player) }

    /**
     * [player]'s own settings for [group] itself, not those they have for its parents.
     */
    fun getSettings(player: UUID, group: UUID): PlayerGroupSettings =
        settings[PlayerGroupSettings.Key(player, group)] ?: PlayerGroupSettings()

    /**
     * Apply [change] to [player]'s settings for a group they belong to.
     */
    fun changeSettings(
        player: UUID,
        groupUuid: UUID,
        change: (PlayerGroupSettings) -> PlayerGroupSettings,
    ): GroupActionResult {
        val group = getMemberGroup(player, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        // Held so the group can't move meanwhile, which carries some settings over
        synchronized(group.topLevel) { updateSettings(player, group, change) }
        return GroupActionResult.Success
    }

    private fun updateSettings(player: UUID, group: Group, change: (PlayerGroupSettings) -> PlayerGroupSettings) {
        settings.compute(PlayerGroupSettings.Key(player, group.uuid)) { key, current ->
            // Queued in here, so two changes at once are saved in the order they were made
            change(current ?: PlayerGroupSettings()).also { settingsWrites.enqueue(key, it) }
        }
        changes.incrementAndGet()
    }

    /**
     * Active groups the player has a pending invite to
     */
    fun getInvitesFor(player: PlayerRef): Map<UUID, Group> {
        return getGroups().filterValues { !it.deleted && it.invites.containsKey(player.uuid) }
    }

    /**
     * The active subgroups directly below [group], by name.
     */
    fun getChildren(group: UUID): List<Group> =
        groups.values.filter { !it.deleted && it.parent == group }.sortedBy { it.name.lowercase() }

    /**
     * How many players hold [role] on an active group of [group]'s tree, which shares its roles.
     */
    fun membersWithRole(group: Group, role: UUID): Int {
        val top = group.topLevel
        return groups.values
            .filter { !it.deleted && it.topLevel === top }
            .flatMap { tree -> tree.membership.filterValues { role in it.roles }.keys }
            .toSet().size
    }

    /**
     * The active group at [path], such as `Icenia/Vault/Doors`, ignoring case.
     */
    fun findByPath(path: String): Group? {
        var found: UUID? = null
        for (name in path.split(Group.PATH_SEPARATOR)) {
            found = activeNames[NameKey(found, name.lowercase())] ?: return null
        }
        return found?.let(::getActiveGroup)
    }

    /**
     * Create a new group with the default roles, Owner, Admin and Member, and the player as Owner.
     *
     * Fails if the name is invalid (see [Group.validateGroupName]) or another active group has it, or if the player
     * already owns [maxTopLevelGroups].
     */
    fun createNewGroup(playerRef: PlayerRef, name: String): CreateGroupResult =
        createNewGroup(playerRef.uuid, playerRef.username, name)

    fun createNewGroup(creator: UUID, creatorName: String, name: String): CreateGroupResult {
        val validName = Group.validateGroupName(name)
            ?: return CreateGroupResult.Failed(GroupActionResult.Error.INVALID_NAME)

        return synchronized(creationLock) {
            if (countOwnedTopLevelGroups(creator) >= maxTopLevelGroups) {
                CreateGroupResult.Failed(GroupActionResult.Error.TOO_MANY_GROUPS)
            } else {
                addGroup(Group.createDefault(validName, creator, creatorName, permissions.all))
            }
        }.also { if (it is CreateGroupResult.Created) eventBus.fireEvent(PlayerJoinGroupEvent(creator, it.group)) }
    }

    /**
     * How many active top-level groups [player] is an Owner of, whether they created them or were made Owner later.
     */
    private fun countOwnedTopLevelGroups(player: UUID): Int = groups.values.count {
        !it.deleted && it.parent == null && it.directRoleOf(player)?.kind == Group.GroupRole.Kind.OWNER
    }

    /**
     * Create a subgroup called [name] below [parentUuid], with no members of its own: members of the parent
     * already belong to it. The actor needs Manage Subgroups on the parent.
     */
    fun createSubgroup(actor: PlayerRef, parentUuid: UUID, name: String): CreateGroupResult =
        createSubgroup(actor.uuid, parentUuid, name)

    fun createSubgroup(actor: UUID, parentUuid: UUID, name: String): CreateGroupResult {
        val parent = getMemberGroup(actor, parentUuid)
            ?: return CreateGroupResult.Failed(GroupActionResult.Error.NOT_FOUND)
        val validName = Group.validateGroupName(name)
        // Held so the parent can't be deleted, or the actor's role changed, between the checks and the add
        return synchronized(parent.topLevel) {
            when {
                parent.deleted -> CreateGroupResult.Failed(GroupActionResult.Error.NOT_FOUND)
                !parent.hasPermission(actor, GroupPermission.MANAGE_SUBGROUPS) ->
                    CreateGroupResult.Failed(GroupActionResult.Error.NO_PERMISSION)
                !canHaveSubgroups(parent) -> CreateGroupResult.Failed(GroupActionResult.Error.TOO_DEEP)
                validName == null -> CreateGroupResult.Failed(GroupActionResult.Error.INVALID_NAME)
                else -> addGroup(Group(name = validName, parent = parent.uuid))
            }
        }
    }

    /**
     * True if [group] is shallow enough to have subgroups below it.
     */
    fun canHaveSubgroups(group: Group): Boolean = group.depth < maxSubgroupDepth

    /**
     * True if an active group below [parent], or an active top-level group if it's null, is called [name],
     * ignoring case. Deleted groups don't keep their name.
     */
    fun isNameTaken(parent: UUID?, name: String): Boolean =
        activeNames.containsKey(NameKey(parent, name.lowercase()))

    /**
     * Add a new group and save it, if its parent is active and no sibling has its name.
     */
    internal fun addGroup(group: Group): CreateGroupResult = when {
        group.parent?.let { getActiveGroup(it) == null } == true ->
            CreateGroupResult.Failed(GroupActionResult.Error.NOT_FOUND)
        group.parent != null && group.ownRoles.isNotEmpty() ->
            error("Subgroup ${group.name} has roles of its own: a tree's roles belong to its top-level group")
        activeNames.putIfAbsent(NameKey.of(group), group.uuid) != null ->
            CreateGroupResult.Failed(GroupActionResult.Error.NAME_TAKEN)
        else -> {
            group.parentGroup = group.parent?.let(groups::get)
            synchronized(group.topLevel) {
                groups[group.uuid] = group
                save(group)
                group.membership.keys.forEach { events.joined(group, it) }
            }
            CreateGroupResult.Created(group)
        }
    }

    fun invitePlayer(actor: PlayerRef, groupUuid: UUID, target: PlayerRef): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        val result = mutate(group) {
            group.invite(actor.uuid, target.uuid, target.username).also {
                if (it == GroupActionResult.Success) logInvite(group, target.uuid)
            }
        }

        if (result == GroupActionResult.Success) {
            // Tagged by group, so invites to several don't replace each other
            target.notify(
                groupsTranslation("invite.received").param("name", group.path),
                tag = "horizons-invite-$groupUuid",
            )
        }
        return result
    }

    fun acceptInvite(player: PlayerRef, groupUuid: UUID): GroupActionResult =
        acceptInvite(player.uuid, player.username, groupUuid)

    fun acceptInvite(player: UUID, username: String, groupUuid: UUID): GroupActionResult {
        val group = getActiveGroup(groupUuid) ?: return GroupActionResult.Error.NOT_INVITED
        return mutate(group) {
            closeInvite(group, player, { group.acceptInvite(player, username) }) {
                it.copy(acceptedAt = System.currentTimeMillis())
            }.also {
                if (it != GroupActionResult.Success) return@also
                events.joined(group, player)
                supersedeInvitesBelow(group, player)
                dropRedundantBelow(group, player, player)
            }
        }.also { if (it == GroupActionResult.Success) eventBus.fireEvent(PlayerJoinGroupEvent(player, group)) }
    }

    /**
     * Remove [player]'s memberships on the subgroups below [group] that no longer add to the role they inherit,
     * after they joined [group] or [actor] changed their role on it. Higher roles stay. Call while holding the
     * group's lock.
     */
    private fun dropRedundantBelow(group: Group, actor: UUID, player: UUID) {
        // Parents first, as whether a membership adds anything depends on those above it
        groups.values
            .filter { it !== group && !it.deleted && group in it.lineage && it.isDirectMember(player) }
            .sortedBy { it.depth }
            .forEach { subgroup -> if (dropRedundantMembership(subgroup, actor, player)) save(subgroup) }
    }

    private fun dropRedundantMembership(group: Group, actor: UUID, player: UUID): Boolean =
        events.ending(GroupEvent.Kind.SUPERSEDED, group, actor, player) { group.dropRedundantMembership(player) }

    /**
     * Close [player]'s invites to the subgroups below [group], which they now belong to through it. Call while
     * holding the group's lock.
     */
    private fun supersedeInvitesBelow(group: Group, player: UUID) {
        groups.values
            .filter { it !== group && group in it.lineage && it.invites.containsKey(player) }
            .forEach { subgroup ->
                closeInvite(subgroup, player, { subgroup.supersedeInvite(player) }) {
                    it.copy(supersededAt = System.currentTimeMillis())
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

    fun removeMember(actor: PlayerRef, groupUuid: UUID, target: UUID): GroupActionResult =
        removeMember(actor.uuid, groupUuid, target)

    fun removeMember(actor: UUID, groupUuid: UUID, target: UUID): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) {
            events.ending(GroupEvent.Kind.REMOVED, group, actor, target) { group.removeMember(actor, target) }
        }
    }

    /**
     * Take [player] out of a group, and out of every subgroup below it that they have a membership of their own on.
     * See [Group.canLeave].
     */
    fun leaveGroup(player: PlayerRef, groupUuid: UUID): GroupActionResult = leaveGroup(player.uuid, groupUuid)

    fun leaveGroup(player: UUID, groupUuid: UUID): GroupActionResult {
        val group = getMemberGroup(player, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) {
            events.ending(GroupEvent.Kind.LEFT, group, player, player) { group.leave(player) }.also {
                if (it != GroupActionResult.Success) return@also
                // Deleted ones too, so they aren't back in one that an admin recovers
                groups.values
                    .filter { other -> other !== group && group in other.lineage && other.isDirectMember(player) }
                    .forEach { subgroup ->
                        events.ending(GroupEvent.Kind.LEFT, subgroup, player, player) {
                            subgroup.membership.remove(player)
                        }
                        save(subgroup)
                    }
            }
        }
    }

    /**
     * The active subgroups below [group] that [player] has a membership of their own on, by path.
     */
    fun getSubgroupMemberships(player: UUID, group: Group): List<Group> =
        withSubgroups(group).filter { it !== group && it.isDirectMember(player) }.sortedBy { it.path.lowercase() }

    fun setMemberRole(actor: PlayerRef, groupUuid: UUID, target: UUID, role: UUID): GroupActionResult =
        setMemberRole(actor.uuid, groupUuid, target, role)

    fun setMemberRole(actor: UUID, groupUuid: UUID, target: UUID, role: UUID): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) {
            events.changingRoles(mapOf(group to listOf(target)), actor) { group.setRole(actor, target, role) }.also {
                if (it == GroupActionResult.Success) dropRedundantBelow(group, actor, target)
            }
        }
    }

    fun createRole(actor: PlayerRef, groupUuid: UUID, name: String): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        val top = group.topLevel
        return mutate(top) { top.createRole(actor.uuid, name) }
    }

    fun renameRole(
                actor: PlayerRef,
        groupUuid: UUID,
        role: UUID,
        name: String,
    ): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        val top = group.topLevel
        return mutate(top) { top.renameRole(actor.uuid, role, name) }
    }

    fun setRolePermission(
                actor: PlayerRef,
        groupUuid: UUID,
        role: UUID,
        permission: RolePermission,
        granted: Boolean,
    ): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        val top = group.topLevel
        return mutate(top) { top.setRolePermission(actor.uuid, role, permission, granted) }
    }

    fun moveRole(actor: PlayerRef, groupUuid: UUID, role: UUID, up: Boolean): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        val top = group.topLevel
        return mutate(top) { top.moveRole(actor.uuid, role, up) }
    }

    fun deleteRole(actor: PlayerRef, groupUuid: UUID, role: UUID): GroupActionResult =
        deleteRole(actor.uuid, groupUuid, role)

    fun deleteRole(actor: UUID, groupUuid: UUID, role: UUID): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        val top = group.topLevel
        return mutate(top) {
            // Members on the rest of the tree lose the role too
            val holders = groups.values.filter { it.topLevel === top }
                .associateWith { it.membership.filterValues { m -> role in m.roles }.keys }
                .filterValues { it.isNotEmpty() }
            events.changingRoles(holders, actor) {
                top.deleteRole(actor, role).also { result ->
                    if (result != GroupActionResult.Success) return@also
                    val below = holders.filterKeys { it !== top }
                    below.keys.forEach { it.dropRole(role) }
                    // Only once all have, as whether a membership still adds anything depends on those above it
                    below.forEach { (subgroup, players) ->
                        players.forEach(subgroup::dropRedundantMembership)
                        save(subgroup)
                    }
                }
            }
        }
    }

    /**
     * Mark a group and every subgroup below it deleted. They stay loaded so whatever they own keeps resolving, but
     * nobody can interact with them. See [Group.deleted] and [Group.canDelete].
     */
    fun deleteGroup(actor: PlayerRef, groupUuid: UUID): GroupActionResult = deleteGroup(actor.uuid, groupUuid)

    fun deleteGroup(actor: UUID, groupUuid: UUID): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) {
            group.canDelete(actor).also {
                if (it != GroupActionResult.Success) return@also
                group.deleted = true
                events.deleted(group, actor)
                activeNames.remove(NameKey.of(group), group.uuid)
                groups.values.filter { other -> !other.deleted && other !== group && group in other.lineage }
                    .forEach { subgroup ->
                        subgroup.deleted = true
                        events.deleted(subgroup, actor)
                        activeNames.remove(NameKey.of(subgroup), subgroup.uuid)
                        save(subgroup)
                    }
            }
        }
    }

    /**
     * The groups [actor] could move [group] below. One may still have a subgroup of the same name.
     */
    fun moveDestinations(actor: UUID, group: Group): List<Group> {
        val levelsBelow = levelsBelow(group)
        return groups.values.filter {
            !it.deleted && checkMove(actor, group, it, levelsBelow) == GroupActionResult.Success
        }
    }

    /**
     * What moving a group below [destinationUuid] would do, or why [actor] can't.
     */
    @Suppress("ReturnCount") // Guard clauses, one per reason to refuse
    fun previewMove(actor: UUID, groupUuid: UUID, destinationUuid: UUID): MovePreview {
        val group = getMemberGroup(actor, groupUuid)
        val destination = getMemberGroup(actor, destinationUuid)
        if (group == null || destination == null) return MovePreview.Failed(GroupActionResult.Error.NOT_FOUND)

        val check = checkMove(actor, group, destination)
        if (check is GroupActionResult.Error) return MovePreview.Failed(check)
        if (isNameTaken(destination.uuid, group.name)) return MovePreview.Failed(GroupActionResult.Error.NAME_TAKEN)
        val before = group.members
        val after = destination.members + group.membership.keys
        return MovePreview.Allowed(losing = (before - after).size, gaining = (after - before).size)
    }

    private fun checkMove(
        actor: UUID,
        group: Group,
        destination: Group,
        levelsBelow: Int = levelsBelow(group),
    ): GroupActionResult {
        val check = group.canMoveTo(actor, destination)
        val tooDeep = destination.depth + 1 + levelsBelow > maxSubgroupDepth
        return if (check == GroupActionResult.Success && tooDeep) GroupActionResult.Error.TOO_DEEP else check
    }

    // Empty if the group was deleted since it was looked up
    private fun levelsBelow(group: Group): Int = withSubgroups(group).maxOfOrNull { it.depth - group.depth } ?: 0

    /**
     * [group] and the active groups below it, parents first.
     */
    private fun withSubgroups(group: Group): List<Group> =
        groups.values.filter { !it.deleted && group in it.lineage }.sortedBy { it.depth }

    /**
     * Move a group below another one in its tree. Its own members, its subgroups and everything it owns go with it.
     * Players who only belonged through its old parent lose it, and the new parent's members gain it. See
     * [Group.canMoveTo].
     */
    fun moveGroup(actor: PlayerRef, groupUuid: UUID, destinationUuid: UUID): GroupActionResult =
        moveGroup(actor.uuid, groupUuid, destinationUuid)

    @Suppress("ReturnCount") // Guard clauses, one per reason to refuse
    fun moveGroup(actor: UUID, groupUuid: UUID, destinationUuid: UUID): GroupActionResult {
        val group = getMemberGroup(actor, groupUuid) ?: return GroupActionResult.Error.NOT_FOUND
        val destination = getMemberGroup(actor, destinationUuid) ?: return GroupActionResult.Error.NOT_FOUND
        return mutate(group) {
            val check = checkMove(actor, group, destination)
            val oldName = NameKey.of(group)
            when {
                // In the same tree, so holding the lock keeps it from being deleted after this
                destination.deleted -> GroupActionResult.Error.NOT_FOUND
                check != GroupActionResult.Success -> check
                activeNames.putIfAbsent(oldName.copy(parent = destination.uuid), group.uuid) != null ->
                    GroupActionResult.Error.NAME_TAKEN
                else -> {
                    val moving = withSubgroups(group)
                    keepHiddenOnMap(moving, destination)
                    group.moveTo(destination)
                    activeNames.remove(oldName, group.uuid)
                    moving.forEach { dropWhatParentsGrant(it, actor) }
                    GroupActionResult.Success
                }
            }
        }
    }

    /**
     * Hiding from a group covers its subgroups, so carry it over for players who chose it on a parent the [moving]
     * groups are leaving, and still belong to them afterwards. They'd otherwise show up on the map without having
     * changed anything.
     */
    private fun keepHiddenOnMap(moving: List<Group>, destination: Group) {
        val staying = moving + destination.lineage
        for (group in moving) {
            group.members
                .filter { player -> group.isDirectMember(player) || destination.isMember(player) }
                .filter { player -> mapOptOutSource(player, group).let { it != null && it !in staying } }
                .forEach { player -> updateSettings(player, group) { it.copy(hiddenOnMap = true) } }
        }
    }

    /**
     * Remove the memberships on [group] that add nothing to what its parents grant, and close the invites of players
     * who belong through them. Call while holding the group's lock.
     */
    private fun dropWhatParentsGrant(group: Group, actor: UUID) {
        val dropped = group.membership.keys.toList().filter { dropRedundantMembership(group, actor, it) }
        if (dropped.isNotEmpty()) save(group)
        group.invites.keys.filter(group::isMember).forEach { player ->
            closeInvite(group, player, { group.supersedeInvite(player) }) {
                it.copy(supersededAt = System.currentTimeMillis())
            }
        }
    }

    /**
     * Store the player's current username on every group they're a direct member of, so offline members display
     * by name.
     */
    fun refreshUsername(player: PlayerRef) {
        getGroups(player).values
            .filter { it.isDirectMember(player.uuid) && it.membership[player.uuid]?.username != player.username }
            .forEach { group ->
                mutate(group) {
                    val membership = group.membership[player.uuid] ?: return@mutate GroupActionResult.Error.NOT_MEMBER
                    group.membership[player.uuid] = membership.copy(username = player.username)
                    GroupActionResult.Success
                }
            }
    }

    /**
     * Apply [change] to the group while holding its tree's lock, then save it if the change succeeded. Another
     * world may have deleted or replaced the group since it was looked up, so those groups aren't changed.
     */
    private fun mutate(
        group: Group,
        change: () -> GroupActionResult,
    ): GroupActionResult = synchronized(group.topLevel) {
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
     * Queue a snapshot of [group] for the database, after changing it. Call while holding its lock, so the snapshot
     * is consistent.
     */
    private fun save(group: Group) {
        changes.incrementAndGet()
        writes.enqueue(group.uuid, group.deepCopy())
    }

    /**
     * A group's place among its siblings: its parent, or null at the top level, and its name in lower case.
     */
    private data class NameKey(val parent: UUID?, val name: String) {
        companion object {
            fun of(group: Group) = NameKey(group.parent, group.name.lowercase())
        }
    }
}
