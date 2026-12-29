package net.civhorizons.horizons.groups.command

import com.hypixel.hytale.server.core.command.system.CommandSender
import com.hypixel.hytale.server.core.command.system.ParseResult
import com.hypixel.hytale.server.core.command.system.arguments.types.SingleArgumentType
import com.hypixel.hytale.server.core.command.system.suggestion.SuggestionResult
import net.civhorizons.horizons.groups.model.Group
import java.util.UUID

/**
 * A group argument, given as the group's path such as `Icenia/Vault`, that autocompletes the paths of the [groups]
 * the player typing it can pick.
 *
 * Set [greedy] when the path is followed by free text in the same argument, such as the message in
 * `/c <group> <message>`. Group names can contain spaces, so that text has to be split by the command.
 */
class GroupArgType(
    usage: String,
    private val greedy: Boolean = false,
    private val groups: (UUID) -> Collection<Group>,
) : SingleArgumentType<String>("horizons-groups.command.group.name", usage) {

    override fun parse(input: String, parseResult: ParseResult): String = input

    override fun isGreedyString(): Boolean = greedy

    override fun suggest(
        sender: CommandSender,
        textAlreadyEntered: String,
        numParametersTyped: Int,
        result: SuggestionResult,
    ) {
        suggestions(textAlreadyEntered, groups(sender.uuid)).forEach { result.suggest(it) }
    }

    companion object {
        /**
         * The paths of [groups] that start with [entered], ignoring case, in alphabetical order.
         */
        fun suggestions(entered: String, groups: Collection<Group>): List<String> =
            groups.map { it.path }
                .filter { it.startsWith(entered.trimStart(), ignoreCase = true) }
                .sortedBy { it.lowercase() }
    }
}
