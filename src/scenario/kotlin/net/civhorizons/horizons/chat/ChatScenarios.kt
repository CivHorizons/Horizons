package net.civhorizons.horizons.chat

import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Group chat and local chat.
 */
@Scenarios
class ChatScenarios : ScenarioSuite {

    @Scenario
    fun `group chat with a message reaches online members and nobody else`() = scenario {
        val owner = puppet("Owner", LEFT)
        val member = puppet("Member", RIGHT)
        val outsider = puppet("Outsider", ACROSS)
        val group = owner.createGroup("Chat", member)
        val text = uniqueName("hello")

        owner.command("c ${group.name} $text")
        member.expectChatText("[${group.name}] ${owner.name}: $text")
        owner.expectChatText("[${group.name}] ${owner.name}: $text")
        outsider.expectNoChatText(text)
    }

    @Scenario
    fun `group chat to a subgroup reaches it and its parents' members, not its subgroups'`() = scenario {
        val owner = puppet("Owner", LEFT)
        val citizen = puppet("Citizen", RIGHT)
        val guard = puppet("Guard", ACROSS)
        val doorman = puppet("Doorman", near = owner)
        val keep = owner.createGroup("Chat", citizen)
        val vault = owner.createSubgroup(keep, "Vault", guard)
        owner.createSubgroup(vault, "Doors", doorman)
        val text = uniqueName("vault")

        owner.command("c ${vault.path} $text")
        val line = "[${vault.path}] ${owner.name}: $text"
        guard.expectChatText(line)
        citizen.expectChatText(line)
        owner.expectChatText(line)
        doorman.expectNoChatText(text)
    }

    @Scenario
    fun `group chat with only a group name sends all chat there until switched back`() = scenario {
        val owner = puppet("Owner", LEFT)
        val member = puppet("Member", RIGHT)
        val outsider = puppet("Outsider", ACROSS)
        val group = owner.createGroup("Chat", member)

        owner.command("c ${group.name}")
        owner.expectChat(FOCUSED)
        val toGroup = uniqueName("secret")
        owner.say(toGroup)
        member.expectChatText("[${group.name}] ${owner.name}: $toGroup")
        outsider.expectNoChatText(toGroup)

        owner.command("c")
        owner.expectChat(UNFOCUSED)
        val toAll = uniqueName("public")
        owner.say(toAll)
        outsider.expectChatText(toAll)
        member.expectNoChatText("[${group.name}] ${owner.name}: $toAll")
    }

    @Scenario
    fun `a player who lost the group they were chatting to is told on joining`() = scenario {
        val owner = puppet("Owner", LEFT)
        val member = puppet("Member", RIGHT)
        val group = owner.createGroup("Chat", member)
        member.command("c ${group.name}")
        member.expectChat(FOCUSED)

        owner.removeMember(group, member)
        member.expectNoChat(LOST)
        member.rejoin()
        member.expectChat(LOST)
    }

    @Scenario
    fun `a message to a group the player was removed from reaches nobody, and the next one is local`() = scenario {
        val owner = puppet("Owner", LEFT)
        val member = puppet("Member", RIGHT)
        val outsider = puppet("Outsider", ACROSS)
        val group = owner.createGroup("Chat", member)
        member.command("c ${group.name}")
        member.expectChat(FOCUSED)
        owner.removeMember(group, member)

        val toGroup = uniqueName("secret")
        member.say(toGroup)
        member.expectChat(LOST)
        outsider.expectNoChatText(toGroup)
        owner.expectNoChatText(toGroup)
        member.expectNoChatText(toGroup)

        val toAll = uniqueName("public")
        member.say(toAll)
        outsider.expectChatText(toAll)
    }

    @Scenario
    fun `group chat to a group you're not in is refused`() = scenario {
        val owner = puppet("Owner", LEFT)
        val stranger = puppet("Stranger", RIGHT)
        val group = owner.createGroup("Chat")
        val text = uniqueName("sneak")

        stranger.command("c ${group.name} $text")
        stranger.expectChat(NOT_FOUND)
        owner.expectNoChatText(text)
    }

    @Scenario
    fun `public chat doesn't reach a player in another world`() = scenario {
        val speaker = puppet("Speaker", LEFT)
        val near = puppet("Near", RIGHT)
        val away = puppet("Away", ACROSS)
        val other = createWorld()
        away.teleport(pos(0, 1, 0), other)
        val text = uniqueName("hi")

        speaker.say(text)
        near.expectChatText(text)
        away.expectNoChatText(text)
    }

    private companion object {
        // Two puppets side by side, and one across from them, all well within local chat's range
        val LEFT = pos(-2, 1, -3)
        val RIGHT = pos(2, 1, -3)
        val ACROSS = pos(0, 1, 3)

        const val FOCUSED = "horizons-chat.group.focused"
        const val UNFOCUSED = "horizons-chat.group.unfocused"
        const val LOST = "horizons-chat.group.lost"
        const val NOT_FOUND = "horizons-chat.group.notfound"
    }
}
