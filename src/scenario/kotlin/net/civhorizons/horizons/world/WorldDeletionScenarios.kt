package net.civhorizons.horizons.world

import com.hypixel.hytale.server.core.universe.Universe
import com.hypixel.hytale.server.core.universe.world.World
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.aegis.AegisScenarioValues.NO_AEGIS
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT_BLOCK
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.ReinforcementConfig
import net.civhorizons.horizons.reinforcement.data.ReinforcementRepository
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.world.shape.baseBlockId
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import java.util.concurrent.CompletableFuture
import kotlin.time.Duration.Companion.seconds

/**
 * What happens to a second world's reinforcements and Aegis when that world goes away.
 */
@Scenarios
class WorldDeletionScenarios : ScenarioSuite {

    @Scenario
    fun `a world's Aegis and reinforcements outlast unloading it, but not deleting it`() = scenario {
        val universe = Universe.get()
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        val other = createWorld()
        onCleanUp { universe.getWorld(other.name)?.let(::delete) }
        moveTo(owner, other)
        expectLoaded(other)
        // It lands in the other world, where the step doesn't look for it
        owner.tryPlace(VAULT, VAULT_BLOCK)
        val key = raiseVaultIn(other, group)
        moveTo(owner, world)
        expectSaved(key, true)

        action("unload the other world") { universe.removeWorld(other.name) }
        owner.command("aegis")
        owner.expectPage("AegisTabPage").expectText("#BlockList[0] #Name", "Vault")
        expectNothingPending()
        expectSaved(key, true)

        val loaded = action("load it again") { universe.loadWorld(other.name).await(60.seconds) }
        action("delete it") { delete(loaded) }
        eventually("its Aegis is forgotten", explain = { "It isn't" }) { aegis.at(key) == null }
        expectSaved(key, false)
        owner.command("aegis")
        owner.expectPage("AegisTabPage").expectText("#BlockMessage", NO_AEGIS)
    }

    private fun delete(world: World) {
        world.worldConfig.isDeleteOnRemove = true
        Universe.get().removeWorld(world.name)
    }

    /**
     * Move [actor] to [target], and wait until they are in it. A teleport to where they already stand in another world
     * doesn't wait for the change of world.
     */
    private fun HorizonsScenarioContext.moveTo(actor: Actor, target: World) {
        actor.teleport(OWNER_SPOT, target)
        eventually(
            "${actor.name} is in ${target.name}",
            within = 10.seconds,
            explain = { "They are in ${actor.puppet.world()?.name ?: "no world"}" },
        ) { actor.puppet.world() === target }
    }

    /**
     * Expect the spot for the Vault to be loaded in [other], with its reinforcements.
     */
    private fun HorizonsScenarioContext.expectLoaded(other: World) {
        val position = at(VAULT_BLOCK)
        eventually("the other world is loaded there", within = 10.seconds, explain = { "It isn't" }) {
            val isLoaded = CompletableFuture<Boolean>()
            other.execute {
                isLoaded.complete(reinforcements.store.locate(other.chunkStore, position)?.isLoading == false)
            }
            isLoaded.await()
        }
    }

    /**
     * Expect every change made so far to reach the database, such as a world's data being deleted.
     */
    private fun HorizonsScenarioContext.expectNothingPending() {
        Horizons.instance.worldModule.deletions.finishChecks(CHECK_TIMEOUT_MILLIS)
        val writer = Horizons.instance.databaseModule.writer
        eventually(
            "nothing is left to save",
            within = 10.seconds,
            explain = { "${writer.pendingCount} changes are" },
        ) { writer.pendingCount == 0 }
    }

    /**
     * Reinforce the Vault at [VAULT_BLOCK] in [other] to [group], raising its field.
     */
    private fun HorizonsScenarioContext.raiseVaultIn(other: World, group: Group): BlockKey {
        val position = at(VAULT_BLOCK)
        val material = ReinforcementConfig.BASIC
        val strength = checkNotNull(reinforcements.config.material(material)).strength
        eventually("the Vault in the other world is reinforced", explain = { "There is no Vault there" }) {
            val reinforced = CompletableFuture<Boolean>()
            other.execute {
                val location = reinforcements.store.locate(other.chunkStore, position)
                    ?.takeIf { baseBlockId(it.blockType?.id) == VAULT && !it.isLoading }
                location?.let { reinforcements.reinforce(it, group.uuid, material, strength) }
                reinforced.complete(location != null)
            }
            reinforced.await()
        }
        return BlockKey(other.worldConfig.uuid, position.x, position.y, position.z)
    }

    private fun HorizonsScenarioContext.expectSaved(key: BlockKey, isSaved: Boolean) {
        val repository = ReinforcementRepository(Horizons.instance.databaseModule.dataSource)
        eventually(
            "the reinforcement is ${if (isSaved) "" else "not "}in the database",
            within = 10.seconds,
            explain = { if (isSaved) "It isn't" else "It still is" },
        ) {
            repository.loadSections(key.world, listOf(key.section)).isNotEmpty() == isSaved
        }
    }

    private companion object {
        const val CHECK_TIMEOUT_MILLIS = 5_000L
    }
}
