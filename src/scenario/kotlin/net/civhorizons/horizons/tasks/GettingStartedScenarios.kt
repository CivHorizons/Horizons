package net.civhorizons.horizons.tasks

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.ScenarioItems.WORKBENCH
import net.civhorizons.horizons.database.sql.bind
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.closeBench
import net.civhorizons.horizons.reinforcement.craft
import net.civhorizons.horizons.reinforcement.openBench
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted.Companion.CRAFT_BENCH
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted.Companion.CRAFT_REINFORCEMENT
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted.Companion.JOIN_GROUP
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted.Companion.LINK_DISCORD
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted.Companion.REINFORCE
import net.civhorizons.horizons.tasks.model.TaskId
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * What ticks off the tasks in Getting Started.
 */
@Scenarios
class GettingStartedScenarios : ScenarioSuite {

    private val tasks get() = Horizons.instance.tasksModule.service

    @Scenario
    fun `creating a group and accepting an invite both count as joining one`() = scenario {
        val owner = puppet("Owner", SPOT)
        val member = puppet("Member", near = owner)

        val group = owner.createGroup("Keep")
        expectDone(owner, JOIN_GROUP)
        owner.invite(group, member)
        pause(200.milliseconds)
        expectDone(member)
        action("${member.name} accepts") { groups.acceptInvite(member.playerRef, group.uuid) }
        expectDone(member, JOIN_GROUP)
    }

    @Scenario
    fun `crafting the bench and reinforcements counts once they are made`() = scenario {
        val player = puppet("Player", SPOT)
        player.place(WORKBENCH, BLOCK)
        BENCH_PARTS.forEach { (item, count) -> player.give(item, count) }
        player.give(ROCK, ROCKS)

        openBench(player, BLOCK)
        craft(player, REINFORCEMENT_BENCH)
        expectDone(player)
        expectDone(player, CRAFT_BENCH, within = CRAFT_TIME)

        closeBench(player)
        player.place(REINFORCEMENT_BENCH, OTHER_BLOCK)
        openBench(player, OTHER_BLOCK)
        craft(player, BASIC)
        expectDone(player, CRAFT_BENCH, CRAFT_REINFORCEMENT, within = CRAFT_TIME)
    }

    @Scenario
    fun `crafting reinforcements at somebody else's bench counts for the bench too`() = scenario {
        val owner = puppet("Owner", SPOT)
        val player = puppet("Player", near = owner)
        owner.place(REINFORCEMENT_BENCH, BLOCK)
        player.give(ROCK, ROCKS)

        openBench(player, BLOCK)
        craft(player, BASIC)
        expectDone(player, CRAFT_BENCH, CRAFT_REINFORCEMENT, within = CRAFT_TIME)
        expectDone(owner)
    }

    @Scenario
    fun `reinforcing a chest counts, but reinforcing stone doesn't`() = scenario {
        val player = puppet("Player", SPOT)
        val group = player.createGroup("Keep")
        player.place(STONE, OTHER_BLOCK)
        player.place(CHEST, BLOCK)

        reinforceByHand(player, OTHER_BLOCK, group)
        pause(200.milliseconds)
        expectDone(player, JOIN_GROUP)
        player.hit(BLOCK)
        removeWhenDone(BLOCK)
        expectReinforced(BLOCK, group, BASIC)
        expectDone(player, JOIN_GROUP, REINFORCE)
    }

    @Scenario
    fun `placing a door in fortify mode counts as reinforcing one`() = scenario {
        val player = puppet("Player", SPOT)
        val group = player.createGroup("Keep")
        player.give(BASIC)

        player.command("rf ${group.name} $BASIC")
        player.expectChat(MODE_FORTIFY)
        player.place(DOOR, BLOCK)
        removeWhenDone(BLOCK)
        expectDone(player, JOIN_GROUP, REINFORCE)
    }

    @Scenario
    fun `leaving the only group doesn't undo the task, and it is still done after rejoining`() = scenario {
        val owner = puppet("Owner", SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Keep", member)
        expectDone(member, JOIN_GROUP)

        owner.removeMember(group, member)
        member.rejoin()
        expectDone(member, JOIN_GROUP)
    }

    /**
     * Linking happens in Discord, so this does what the bot would. Without a bot, nobody can link, and no task
     * may ask for it.
     */
    @Scenario
    fun `linking a Discord account counts, and is only asked for where there is a bot`() = scenario {
        val player = puppet("Player", SPOT)
        expectDone(player)
        val isAsked = tasks.lists.single { it.id == GettingStarted.ID }.tasks.any { it.id == LINK_DISCORD }
        expect("linking is a task only if there is a bot") { if (isAsked != hasBot()) fail("Asked for: $isAsked") }
        if (!isAsked) return@scenario

        action("${player.name} links their account") {
            Horizons.instance.databaseModule.dataSource.connection.use { connection ->
                connection.prepareStatement(
                    "INSERT INTO discord.linked_account (code_id, discord_id, player_id) VALUES (?, ?, ?)",
                ).use {
                    it.bind(UUID.randomUUID(), player.uuid.leastSignificantBits, player.uuid)
                    it.executeUpdate()
                }
            }
        }
        expectDone(player, LINK_DISCORD, within = LINK_TIME)
    }

    private fun hasBot(): Boolean {
        Horizons.instance.databaseModule.dataSource.connection.use { connection ->
            connection.prepareStatement("SELECT to_regclass('discord.linked_account') IS NOT NULL").use { statement ->
                statement.executeQuery().use { return it.next() && it.getBoolean(1) }
            }
        }
    }

    private fun HorizonsScenarioContext.reinforceByHand(actor: Actor, at: Pos, group: Group) {
        actor.command("rr ${group.name}")
        actor.expectChat(MODE_REINFORCE)
        actor.hold(BASIC, 2)
        actor.hit(at)
        removeWhenDone(at)
        expectReinforced(at, group, BASIC)
    }

    /**
     * Expect [player] to have done exactly [done], of every list.
     */
    private fun HorizonsScenarioContext.expectDone(
        player: Actor,
        vararg done: TaskId,
        within: Duration = 2.seconds,
    ) = eventually(
        "${player.name} has done ${done.map { it.task }}",
        within = within,
        explain = { "They have done ${doneBy(player)}" },
    ) { doneBy(player) == done.toSet() }

    private fun doneBy(player: Actor): Set<TaskId> =
        tasks.lists.flatMap { it.tasks }.map { it.id }.filterTo(HashSet()) { tasks.isDone(player.uuid, it) }

    private companion object {
        const val REINFORCEMENT_BENCH = "Horizons_Bench_Reinforcement"
        const val ROCK = "Rock_Stone"
        const val ROCKS = 8
        val BENCH_PARTS = mapOf("Ingredient_Bar_Iron" to 4, "Wood_Oak_Trunk" to 10, ROCK to 10)

        const val MODE_REINFORCE = "horizons-reinforcement.mode.reinforce"
        const val MODE_FORTIFY = "horizons-reinforcement.mode.fortify"

        val SPOT = pos(0, 1, -3)
        val BLOCK = pos(0, 1, 0)
        val OTHER_BLOCK = pos(3, 1, 0)

        // The bench takes three seconds to craft, and the links are read every thirty
        val CRAFT_TIME = 10.seconds
        val LINK_TIME = 40.seconds
    }
}
