package net.civhorizons.horizons.groups.model

import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.Universe
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * A group, shared by every world in the universe. Worlds tick on their own threads, so GroupsService serializes
 * changes per tree of groups, and the maps are concurrent so pages can read while another world writes.
 *
 * A top-level group holds the roles of its whole tree: subgroups share them and hold none of their own.
 */
// Guard clauses read as the rule list for each operation, and the group owns all of its rules.
@Suppress("ReturnCount", "TooManyFunctions")
class Group(
    var uuid: UUID = UUID.randomUUID(),
    var name: String = "",
    parent: UUID? = null,

    roles: Array<GroupRole> = arrayOf(),
    var membership: MutableMap<UUID, GroupMembershipData> = ConcurrentHashMap(),
    var invites: MutableMap<UUID, GroupInviteData> = ConcurrentHashMap(),
    /**
     * Deleted groups stay loaded so what they own, like reinforcements, doesn't vanish, but nobody can interact
     * with them or through them. An admin recovers one by setting `deleted` back to false in the database and
     * restarting.
     */
    var deleted: Boolean = false,
) {

    /**
     * The UUID of the group this is a subgroup of, or null for a top-level group.
     */
    @Volatile
    var parent: UUID? = parent
        private set

    /**
     * The group this is a subgroup of. GroupsService links it when the group is loaded or added: until then a group
     * stands alone, as its own top-level group.
     */
    @Volatile
    var parentGroup: Group? = null
        internal set

    /**
     * This group, then its parents up to the top-level group. A group never moves below itself, so the
     * chain can't loop.
     */
    val lineage: Sequence<Group> get() = generateSequence(this) { it.parentGroup }

    /**
     * The names of this group and its parents, from the top-level group down, such as `Icenia/Vault/Doors`.
     * Unique among active groups, so it is how players name a group.
     */
    val path: String get() = lineage.toList().asReversed().joinToString(PATH_SEPARATOR.toString()) { it.name }

    /**
     * The top-level group of this group's tree, which holds the tree's roles.
     */
    val topLevel: Group get() = lineage.last()

    /**
     * The roles this group holds itself. Only a top-level group has any.
     */
    internal var ownRoles: Array<GroupRole> = roles
        private set

    /**
     * The roles of this group's tree, in rank order, held by its top-level group.
     */
    var roles: Array<GroupRole>
        get() = topLevel.ownRoles
        set(value) {
            topLevel.ownRoles = value
        }

    private val isTopLevel: Boolean get() = topLevel === this

    /**
     * A copy sharing nothing mutable with this group, to hand to the database writer. Take it while holding the
     * lock of the group's tree.
     *
     * The copy stands alone, so a subgroup's copy has no roles. Each member's own role on this group is resolved
     * against the tree's roles instead, falling back to Member if theirs is somehow gone, and members left with
     * no role are dropped.
     */
    fun deepCopy(): Group = Group(
        uuid = uuid,
        name = name,
        parent = parent,
        roles = Array(ownRoles.size) { ownRoles[it].copy() },
        membership = ConcurrentHashMap(
            membership.mapNotNull { (player, data) ->
                val role = directRoleOf(player) ?: memberRole() ?: return@mapNotNull null
                player to data.copy(roles = setOf(role.uuid))
            }.toMap(),
        ),
        invites = ConcurrentHashMap(invites.mapValues { it.value.copy() }),
        deleted = deleted,
    )

    /**
     * Return true if the player's effective role grants the permission. Owners hold every permission.
     */
    fun hasPermission(player: UUID, permission: RolePermission): Boolean {
        val role = roleOf(player) ?: return false
        return role.grants(permission)
    }

    fun playerHasPermission(player: PlayerRef, permission: RolePermission): Boolean =
        hasPermission(player.uuid, permission)

    /**
     * True if the player is a member of this group or of any of its parents, whose memberships apply here too.
     */
    fun isMember(player: UUID): Boolean = lineage.any { it.isDirectMember(player) }

    fun isPlayerMember(player: PlayerRef): Boolean = isMember(player.uuid)

    /**
     * Everyone who belongs to this group: its own members and those of its parents.
     */
    val members: Set<UUID> get() = lineage.flatMap { it.membership.keys }.toSet()

    /**
     * The group, this one or a parent, whose membership gives [member] their role here.
     */
    fun roleSourceOf(member: UUID): Group? {
        val role = roleOf(member) ?: return null
        return lineage.firstOrNull { it.directRoleOf(member)?.uuid == role.uuid }
    }

    /**
     * True if the player has a membership on this group itself, not only through a parent.
     */
    fun isDirectMember(player: UUID): Boolean = membership.containsKey(player)

    /**
     * The member's effective role: the highest-ranked of their roles on this group and its parents. A membership
     * on a subgroup can only add to what a parent grants.
     */
    fun roleOf(member: UUID): GroupRole? =
        lineage.mapNotNull { it.directRoleOf(member) }.minByOrNull { rankOf(it.uuid) }

    /**
     * The highest-ranked role the member holds on this group's parents, which applies here too.
     */
    fun inheritedRoleOf(member: UUID): GroupRole? = parentGroup?.roleOf(member)

    /**
     * The member's role on this group itself, ignoring parents. A membership holds exactly one role.
     */
    fun directRoleOf(member: UUID): GroupRole? {
        val roleUUIDs = membership[member]?.roles ?: return null
        return roles.firstOrNull { roleUUIDs.contains(it.uuid) }
    }

    fun findRole(role: UUID): GroupRole? = roles.find { it.uuid == role }

    /**
     * The protected Member role that new and displaced members fall back to.
     */
    fun memberRole(): GroupRole? = roles.find { it.kind == GroupRole.Kind.MEMBER }

    /**
     * Position in the role order, 0 being the highest. -1 if the role doesn't exist.
     */
    fun rankOf(role: UUID): Int = roles.indexOfFirst { it.uuid == role }

    /**
     * True if [actor] may act on [role]: Owners outrank every role, everyone else only the roles below their own.
     */
    fun outranksRole(actor: UUID, role: UUID): Boolean {
        val actorRole = roleOf(actor) ?: return false
        if (actorRole.kind == GroupRole.Kind.OWNER) return true
        val target = rankOf(role)
        return target >= 0 && rankOf(actorRole.uuid) < target
    }

    /**
     * True if [actor] may act on [member]'s membership on this group, compared by that membership's own role:
     * what they inherit from parents isn't changed by it. Nobody acts on themselves, and since only an Owner
     * outranks an Owner, a group can never lose its last Owner.
     */
    fun outranksMember(actor: UUID, member: UUID): Boolean {
        if (actor == member) return false
        val role = directRoleOf(member) ?: return false
        return outranksRole(actor, role.uuid)
    }

    /**
     * Display name for a member: stored username, then online username, then UUID.
     */
    fun memberName(member: UUID): String =
        lineage.firstNotNullOfOrNull { group -> group.membership[member]?.username?.takeIf { it.isNotEmpty() } }
            ?: Universe.get().getPlayer(member)?.username
            ?: member.toString()

    fun invite(actor: UUID, target: UUID, username: String): GroupActionResult {
        if (!hasPermission(actor, GroupPermission.INVITE_MEMBERS)) return GroupActionResult.Error.NO_PERMISSION
        if (isMember(target)) return GroupActionResult.Error.ALREADY_MEMBER
        if (invites.containsKey(target)) return GroupActionResult.Error.ALREADY_INVITED

        invites[target] = GroupInviteData(inviter = actor, username = username)
        return GroupActionResult.Success
    }

    fun acceptInvite(player: UUID, username: String): GroupActionResult {
        if (!invites.containsKey(player)) return GroupActionResult.Error.NOT_INVITED
        // They joined a parent since the invite was sent, which already covers this group
        if (isMember(player)) return GroupActionResult.Error.ALREADY_MEMBER
        val memberRole = memberRole() ?: return GroupActionResult.Error.ROLE_NOT_FOUND

        invites.remove(player)
        membership[player] = GroupMembershipData(roles = setOf(memberRole.uuid), username = username)
        return GroupActionResult.Success
    }

    fun declineInvite(player: UUID): GroupActionResult =
        if (invites.remove(player) == null) GroupActionResult.Error.NOT_INVITED else GroupActionResult.Success

    /**
     * Drop the player's invite once they belong to this group through a parent.
     */
    fun supersedeInvite(player: UUID): GroupActionResult {
        if (!invites.containsKey(player)) return GroupActionResult.Error.NOT_INVITED
        if (!isMember(player)) return GroupActionResult.Error.NOT_MEMBER

        invites.remove(player)
        return GroupActionResult.Success
    }

    fun revokeInvite(actor: UUID, target: UUID): GroupActionResult {
        if (!hasPermission(actor, GroupPermission.INVITE_MEMBERS)) return GroupActionResult.Error.NO_PERMISSION
        return if (invites.remove(target) == null) GroupActionResult.Error.NOT_INVITED else GroupActionResult.Success
    }

    fun removeMember(actor: UUID, target: UUID): GroupActionResult {
        if (!hasPermission(actor, GroupPermission.REMOVE_MEMBERS)) return GroupActionResult.Error.NO_PERMISSION
        // Only a membership on this group can be removed here, not one inherited from a parent
        if (!isDirectMember(target)) return GroupActionResult.Error.NOT_MEMBER
        if (!outranksMember(actor, target)) return GroupActionResult.Error.NO_PERMISSION

        membership.remove(target)
        return GroupActionResult.Success
    }

    /**
     * The group [player] has to leave to be out of this one: the highest in the lineage they have a membership on, as
     * leaving it covers everything below. Null if they aren't a member.
     */
    fun groupToLeave(player: UUID): Group? = lineage.lastOrNull { it.isDirectMember(player) }

    /**
     * Whether [player] may leave this group. They can't while they also belong through a parent, or while they're the
     * last Owner of a top-level group. A subgroup can lose its own last Owner, since the top-level group's own it too.
     */
    fun canLeave(player: UUID): GroupActionResult {
        val toLeave = groupToLeave(player) ?: return GroupActionResult.Error.NOT_MEMBER
        return when {
            toLeave !== this -> GroupActionResult.Error.MEMBER_THROUGH_PARENT
            isTopLevel && isOnlyOwner(player) -> GroupActionResult.Error.LAST_OWNER
            else -> GroupActionResult.Success
        }
    }

    private fun isOnlyOwner(player: UUID): Boolean =
        membership.keys.filter { directRoleOf(it)?.kind == GroupRole.Kind.OWNER } == listOf(player)

    /**
     * End [player]'s own membership on this group. Those on the groups below it are ended by GroupsService.
     */
    fun leave(player: UUID): GroupActionResult = canLeave(player).also {
        if (it == GroupActionResult.Success) membership.remove(player)
    }

    /**
     * Give [target] [role] on this group. A member who belongs through a parent gets a membership here, holding a role
     * above the one they inherit. Setting someone back to the role they inherit removes their membership here.
     */
    fun setRole(actor: UUID, target: UUID, role: UUID): GroupActionResult {
        if (!hasPermission(actor, GroupPermission.ASSIGN_ROLES)) return GroupActionResult.Error.NO_PERMISSION
        if (!isMember(target)) return GroupActionResult.Error.NOT_MEMBER
        val newRole = findRole(role) ?: return GroupActionResult.Error.ROLE_NOT_FOUND
        // Both ends must be below the actor, so nobody can promote anyone to or above their own rank
        if (!outranksMemberHere(actor, target) || !outranksRole(actor, newRole.uuid)) {
            return GroupActionResult.Error.NO_PERMISSION
        }

        val inherited = inheritedRoleOf(target)
        val rank = rankOf(newRole.uuid)
        return when {
            inherited == null || rank < rankOf(inherited.uuid) -> {
                val current = membership[target]
                membership[target] = current?.copy(roles = setOf(newRole.uuid))
                    ?: GroupMembershipData(roles = setOf(newRole.uuid), username = memberName(target))
                GroupActionResult.Success
            }
            // Back to what a parent grants, so the membership here adds nothing
            rank == rankOf(inherited.uuid) && membership.remove(target) != null -> GroupActionResult.Success
            else -> GroupActionResult.Error.ROLE_INHERITED
        }
    }

    /**
     * Remove [member]'s membership on this group if its role doesn't rank above the one they inherit, so it adds
     * nothing. True if it was removed.
     */
    fun dropRedundantMembership(member: UUID): Boolean {
        val own = directRoleOf(member) ?: return false
        val inherited = inheritedRoleOf(member) ?: return false
        if (rankOf(own.uuid) < rankOf(inherited.uuid)) return false
        return membership.remove(member) != null
    }

    /**
     * True if [actor] may change [member]'s role on this group: compared by their membership here, or by the role
     * they inherit if they have none here.
     */
    fun outranksMemberHere(actor: UUID, member: UUID): Boolean {
        if (actor == member) return false
        val role = directRoleOf(member) ?: inheritedRoleOf(member) ?: return false
        return outranksRole(actor, role.uuid)
    }

    /**
     * The roles [actor] could give [member] on this group: those below the actor's own, and no lower than what the
     * member inherits. Empty if the actor can't change the member's role at all.
     */
    fun assignableRoles(actor: UUID, member: UUID): List<GroupRole> {
        if (!hasPermission(actor, GroupPermission.ASSIGN_ROLES) || !outranksMemberHere(actor, member)) {
            return emptyList()
        }
        val floor = inheritedRoleOf(member)?.let { rankOf(it.uuid) } ?: roles.lastIndex
        return roles.filterIndexed { rank, role -> rank <= floor && outranksRole(actor, role.uuid) }
    }

    /**
     * A subgroup is deleted by whoever manages subgroups on its parent, and a top-level group by whoever may delete
     * the group.
     */
    fun canDelete(actor: UUID): GroupActionResult {
        val allowed = parentGroup?.hasPermission(actor, GroupPermission.MANAGE_SUBGROUPS)
            ?: hasPermission(actor, GroupPermission.DELETE_GROUP)
        return if (allowed) GroupActionResult.Success else GroupActionResult.Error.NO_PERMISSION
    }

    /**
     * Whether [actor] may move this group below [destination]. A group stays below its top-level group, and only an
     * Owner of that one can move it: a role on part of the tree isn't enough.
     */
    fun canMoveTo(actor: UUID, destination: Group): GroupActionResult = when {
        topLevel.roleOf(actor)?.kind != GroupRole.Kind.OWNER -> GroupActionResult.Error.NO_PERMISSION
        this in destination.lineage -> GroupActionResult.Error.MOVED_INTO_ITSELF
        destination.topLevel !== topLevel -> GroupActionResult.Error.OTHER_TOP_LEVEL
        destination === parentGroup -> GroupActionResult.Error.ALREADY_THERE
        else -> GroupActionResult.Success
    }

    /**
     * Put this group below [destination], once [canMoveTo] allows it.
     */
    internal fun moveTo(destination: Group) {
        parentGroup = destination
        parent = destination.uuid
    }

    /**
     * How far below its top-level group this group is: 0 for a top-level group.
     */
    val depth: Int get() = lineage.count() - 1

    // Roles belong to the whole tree, so they're managed on its top-level group, with the permissions held there

    fun canManageRole(actor: UUID, role: UUID): Boolean {
        if (!isTopLevel) return topLevel.canManageRole(actor, role)
        return hasPermission(actor, GroupPermission.MANAGE_ROLES) && outranksRole(actor, role)
    }

    fun createRole(actor: UUID, name: String): GroupActionResult {
        if (!isTopLevel) return topLevel.createRole(actor, name)
        if (!hasPermission(actor, GroupPermission.MANAGE_ROLES)) return GroupActionResult.Error.NO_PERMISSION
        val validName = validateName(name) ?: return GroupActionResult.Error.INVALID_ROLE_NAME
        if (isRoleNameTaken(validName, except = null)) return GroupActionResult.Error.ROLE_NAME_TAKEN

        // New roles start at the lowest custom rank, just above Member
        roles = roles.toMutableList().apply { add(lastIndex, GroupRole(name = validName)) }.toTypedArray()
        return GroupActionResult.Success
    }

    fun renameRole(actor: UUID, role: UUID, name: String): GroupActionResult {
        if (!isTopLevel) return topLevel.renameRole(actor, role, name)
        val target = findRole(role) ?: return GroupActionResult.Error.ROLE_NOT_FOUND
        if (!canManageRole(actor, role)) return GroupActionResult.Error.NO_PERMISSION
        val validName = validateName(name) ?: return GroupActionResult.Error.INVALID_ROLE_NAME
        if (isRoleNameTaken(validName, except = role)) return GroupActionResult.Error.ROLE_NAME_TAKEN

        target.name = validName
        return GroupActionResult.Success
    }

    fun setRolePermission(
        actor: UUID,
        role: UUID,
        permission: RolePermission,
        granted: Boolean,
    ): GroupActionResult {
        if (!isTopLevel) return topLevel.setRolePermission(actor, role, permission, granted)
        val target = findRole(role) ?: return GroupActionResult.Error.ROLE_NOT_FOUND
        if (target.kind == GroupRole.Kind.OWNER) return GroupActionResult.Error.ROLE_PROTECTED
        if (!canManageRole(actor, role)) return GroupActionResult.Error.NO_PERMISSION
        // Nobody can hand out a permission they don't hold themselves
        if (!hasPermission(actor, permission)) return GroupActionResult.Error.NO_PERMISSION

        target.permissions =
            if (granted) target.permissions + permission.name else target.permissions - permission.name
        return GroupActionResult.Success
    }

    fun canMoveRole(actor: UUID, role: UUID, up: Boolean): Boolean =
        checkMove(actor, role, up) == GroupActionResult.Success

    /**
     * Swap a custom role with its neighbour above or below.
     */
    fun moveRole(actor: UUID, role: UUID, up: Boolean): GroupActionResult {
        if (!isTopLevel) return topLevel.moveRole(actor, role, up)
        val check = checkMove(actor, role, up)
        if (check != GroupActionResult.Success) return check

        val from = rankOf(role)
        val to = if (up) from - 1 else from + 1
        roles = roles.copyOf().also {
            it[from] = roles[to]
            it[to] = roles[from]
        }
        return GroupActionResult.Success
    }

    /**
     * Delete a custom role. Its members on this group fall back to Member: members on the rest of the tree are
     * moved with [dropRole].
     */
    fun deleteRole(actor: UUID, role: UUID): GroupActionResult {
        if (!isTopLevel) return topLevel.deleteRole(actor, role)
        val target = findRole(role) ?: return GroupActionResult.Error.ROLE_NOT_FOUND
        if (target.kind != GroupRole.Kind.CUSTOM) return GroupActionResult.Error.ROLE_PROTECTED
        if (!canManageRole(actor, role)) return GroupActionResult.Error.NO_PERMISSION
        if (memberRole() == null) return GroupActionResult.Error.ROLE_NOT_FOUND

        dropRole(role)
        roles = roles.filter { it.uuid != role }.toTypedArray()
        return GroupActionResult.Success
    }

    /**
     * Move this group's members who hold [role] to the Member role.
     */
    internal fun dropRole(role: UUID) {
        val fallback = memberRole() ?: return
        membership.replaceAll { _, data ->
            if (data.roles.contains(role)) data.copy(roles = setOf(fallback.uuid)) else data
        }
    }

    private fun checkMove(actor: UUID, role: UUID, up: Boolean): GroupActionResult {
        if (!isTopLevel) return topLevel.checkMove(actor, role, up)
        val target = findRole(role) ?: return GroupActionResult.Error.ROLE_NOT_FOUND
        if (target.kind != GroupRole.Kind.CUSTOM) return GroupActionResult.Error.ROLE_PROTECTED
        if (!canManageRole(actor, role)) return GroupActionResult.Error.NO_PERMISSION

        // Custom roles always sit between Owner and Member, so the neighbour always exists
        val neighbour = roles[rankOf(role) + if (up) -1 else 1]
        if (neighbour.kind != GroupRole.Kind.CUSTOM) return GroupActionResult.Error.ROLE_PROTECTED
        // Swapping with a role the actor doesn't outrank would lift this role to the actor's own rank
        if (!outranksRole(actor, neighbour.uuid)) return GroupActionResult.Error.NO_PERMISSION
        return GroupActionResult.Success
    }

    private fun isRoleNameTaken(name: String, except: UUID?): Boolean =
        roles.any { it.uuid != except && it.name.equals(name, ignoreCase = true) }

    companion object {
        const val DEFAULT_OWNER_ROLE = "Owner"
        const val DEFAULT_ADMIN_ROLE = "Admin"
        const val DEFAULT_MEMBER_ROLE = "Member"
        const val MAX_NAME_LENGTH = 32

        /**
         * Separates the names in a group's path, such as `Icenia/Vault`.
         */
        const val PATH_SEPARATOR = '/'

        /**
         * Returns the trimmed name if it is a valid role or other name, or null.
         */
        fun validateName(raw: String): String? = raw.trim().takeIf { it.length in 1..MAX_NAME_LENGTH }

        /**
         * Letters and digits only, so names fold to lower case the same way here and in the database.
         */
        private val GROUP_NAME = Regex("[A-Za-z0-9]+")

        /**
         * Returns the trimmed name if it is a valid group name, or null.
         */
        fun validateGroupName(raw: String): String? = validateName(raw)?.takeIf { GROUP_NAME.matches(it) }

        /**
         * Create a group with the default roles, Owner, Admin, and Member, and the creator as Owner.
         *
         * @param permissions every registered permission, to give Admin and Member those they have by default
         */
        fun createDefault(
            name: String,
            creator: UUID,
            creatorName: String,
            permissions: Collection<RolePermission>,
        ): Group {
            fun defaultsOf(role: DefaultRole) =
                permissions.filter { it.grantedFrom >= role }.map { it.name }.toSet()

            val ownerRole = GroupRole(name = DEFAULT_OWNER_ROLE, kind = GroupRole.Kind.OWNER)
            val adminRole = GroupRole(name = DEFAULT_ADMIN_ROLE, permissions = defaultsOf(DefaultRole.ADMIN))
            val memberRole = GroupRole(
                name = DEFAULT_MEMBER_ROLE,
                permissions = defaultsOf(DefaultRole.MEMBER),
                kind = GroupRole.Kind.MEMBER,
            )

            return Group(
                name = name,
                roles = arrayOf(ownerRole, adminRole, memberRole),
                membership = ConcurrentHashMap(mapOf(
                    creator to GroupMembershipData(roles = setOf(ownerRole.uuid), username = creatorName)
                ))
            )
        }
    }

    /**
     * @param joinedAt epoch milliseconds when they joined
     */
    data class GroupMembershipData(
        var roles: Set<UUID> = setOf(),
        var username: String = "",
        var joinedAt: Long = System.currentTimeMillis(),
    )

    /**
     * A pending invite. Invites are also kept as a log in the database, under [id].
     *
     * @param createdAt epoch milliseconds when it was sent
     */
    data class GroupInviteData(
        var inviter: UUID = UUID(0, 0),
        var username: String = "",
        var id: UUID = UUID.randomUUID(),
        var createdAt: Long = System.currentTimeMillis(),
    )

    data class GroupRole(
        var uuid: UUID = UUID.randomUUID(),
        var name: String = "",
        /**
         * The names of the granted permissions. They can include some that aren't registered: groups load before the
         * modules after them register theirs, and a grant is kept if its module is missing.
         */
        var permissions: Set<String> = setOf(),
        var kind: Kind = Kind.CUSTOM,
    ) {
        /**
         * True if the role has [permission]. Owner has every permission.
         */
        fun grants(permission: RolePermission): Boolean = kind == Kind.OWNER || permission.name in permissions

        /**
         * Owner and Member are protected: they always exist, Owner first and Member last.
         */
        enum class Kind {
            OWNER,
            MEMBER,
            CUSTOM,
        }
    }
}
