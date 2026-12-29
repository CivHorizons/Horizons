package net.civhorizons.horizons.groups.model

import net.civhorizons.horizons.aegis.model.AegisPermission
import net.civhorizons.horizons.groups.ui.groupsTranslation
import net.civhorizons.horizons.reinforcement.model.ReinforcementPermission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PermissionRegistryTest {

    private val registry = PermissionRegistry()

    private fun section(id: String, vararg permissions: RolePermission) =
        PermissionSection(id, permissions.toList(), ::groupsTranslation)

    @Test
    fun `sections keep the order they were registered in`() {
        registry.register(section("reinforcement", ReinforcementPermission.REINFORCE, ReinforcementPermission.ACCESS))
        registry.register(section("aegis", AegisPermission.MANAGE_AEGIS))

        assertEquals(listOf("reinforcement", "aegis"), registry.sections.map { it.id })
        assertEquals(
            listOf(
                ReinforcementPermission.REINFORCE,
                ReinforcementPermission.ACCESS,
                AegisPermission.MANAGE_AEGIS,
            ),
            registry.all,
        )
    }

    @Test
    fun `permissions are found by name once registered`() {
        assertNull(registry.find("MANAGE_AEGIS"))

        registry.register(section("aegis", AegisPermission.MANAGE_AEGIS))

        assertEquals(AegisPermission.MANAGE_AEGIS, registry.find("MANAGE_AEGIS"))
    }

    @Test
    fun `a section can only be registered once`() {
        registry.register(section("aegis", AegisPermission.MANAGE_AEGIS))

        assertFailsWith<IllegalArgumentException> { registry.register(section("aegis")) }
    }

    @Test
    fun `two modules can't use the same permission name`() {
        val clash = object : RolePermission {
            override val name = "MANAGE_AEGIS"
            override val grantedFrom = DefaultRole.MEMBER
        }
        registry.register(section("aegis", AegisPermission.MANAGE_AEGIS))

        assertFailsWith<IllegalArgumentException> { registry.register(section("other", clash)) }
        assertEquals(listOf("aegis"), registry.sections.map { it.id })
    }
}
