package net.civhorizons.horizons.chat

import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * Group chat and local chat.
 */
class ChatScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("/c <group> <message> reaches online members and nobody else") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 2, 1, -3)
            val outsider = puppet("Outsider", 0, 1, 3)
            val group = createGroup("Chat", owner, member)
            val text = uniqueName("hello")

            command(owner, "c ${group.name} $text")
            expectChatText(member, "[${group.name}] ${owner.name}: $text")
            expectChatText(owner, "[${group.name}] ${owner.name}: $text")
            expectNoChatText(outsider, text)
        },

        scenario("/c <group> sends all chat to the group until /c switches back") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 2, 1, -3)
            val outsider = puppet("Outsider", 0, 1, 3)
            val group = createGroup("Chat", owner, member)

            command(owner, "c ${group.name}")
            expectChat(owner, FOCUSED)
            val toGroup = uniqueName("secret")
            say(owner, toGroup)
            expectChatText(member, "[${group.name}] ${owner.name}: $toGroup")
            expectNoChatText(outsider, toGroup)

            command(owner, "c")
            expectChat(owner, UNFOCUSED)
            val toAll = uniqueName("public")
            say(owner, toAll)
            expectChatText(outsider, toAll)
            expectNoChatText(member, "[${group.name}] ${owner.name}: $toAll")
        },

        scenario("/c to a group you're not in is refused") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", 2, 1, -3)
            val group = createGroup("Chat", owner)
            val text = uniqueName("sneak")

            command(stranger, "c ${group.name} $text")
            expectChat(stranger, NOT_FOUND)
            expectNoChatText(owner, text)
        },

        scenario("public chat doesn't reach a player in another world") {
            val speaker = puppet("Speaker", -2, 1, -3)
            val near = puppet("Near", 2, 1, -3)
            val away = puppet("Away", 0, 1, 3)
            val other = createWorld()
            teleport(away, 0, 1, 0, other)
            val text = uniqueName("hi")

            say(speaker, text)
            expectChatText(near, text)
            expectNoChatText(away, text)
        },
    )

    private companion object {
        const val FOCUSED = "horizons-chat.group.focused"
        const val UNFOCUSED = "horizons-chat.group.unfocused"
        const val NOT_FOUND = "horizons-chat.group.notfound"
    }
}
