package net.civhorizons.horizons.groups.model

import com.hypixel.hytale.server.core.Message

/**
 * Every permission a role can grant.
 *
 * Modules register theirs during setup. Sections appear in registration order.
 */
class PermissionRegistry {

    private val registered = LinkedHashMap<String, PermissionSection>()

    val sections: Collection<PermissionSection> get() = registered.values

    val all: List<RolePermission> get() = sections.flatMap { it.permissions }

    fun register(section: PermissionSection) {
        require(section.id !in registered) { "Permission section ${section.id} is already registered" }
        val names = (all + section.permissions).map { it.name }
        val repeated = names.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        require(repeated.isEmpty()) { "Permissions $repeated of section ${section.id} are already registered" }
        registered[section.id] = section
    }

    fun find(name: String): RolePermission? = all.find { it.name == name }
}

/**
 * Permissions listed together under one heading, usually all of a module's.
 *
 * @param id stable identifier, used in UI events
 * @param translate the module's own translations. They need `permission.title`, and `permission.<name>.name` and
 *   `permission.<name>.description` for each permission, its name in lower case without underscores.
 */
class PermissionSection(
    val id: String,
    val permissions: List<RolePermission>,
    private val translate: (String) -> Message,
) {
    val title: Message get() = translate("permission.title")

    fun nameOf(permission: RolePermission): Message = translate("permission.${permission.key}.name")

    fun descriptionOf(permission: RolePermission): Message = translate("permission.${permission.key}.description")

    private val RolePermission.key get() = name.lowercase().replace("_", "")
}
