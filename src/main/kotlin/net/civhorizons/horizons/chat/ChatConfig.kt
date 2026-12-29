package net.civhorizons.horizons.chat

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import net.civhorizons.horizons.chat.task.Announcements

class ChatConfig(
    var announcements: Announcements = Announcements(),
) {
    companion object {
        val CODEC: BuilderCodec<ChatConfig> = BuilderCodec.builder(ChatConfig::class.java, ::ChatConfig)
            .append(KeyedCodec("Announcements", Announcements.CODEC),
                { config, announcements -> config.announcements = announcements },
                { it.announcements },
            ).add()
            .build()
    }

    /**
     * Hints and information about the server, posted in chat every so often.
     */
    class Announcements(
        // Whether announcements are sent
        var enabled: Boolean = true,
        // Time between announcements
        var intervalMinutes: Int = DEFAULT_INTERVAL_MINUTES,
        // What is announced, one message at a time, in a random order
        var messages: List<String> = DEFAULT_MESSAGES,
    ) {
        companion object {
            const val DEFAULT_INTERVAL_MINUTES = 15

            val DEFAULT_MESSAGES = listOf(
                "Press H to open the Horizons menu. You can change the key in your settings.",
                "Nearly everything you own belongs to a group, even if you're its only member. Create one in /groups.",
                "Been invited to a group? Accept it under Pending Invites in /groups.",
                "Anyone can open an ordinary chest. Reinforce yours so that only your group can. " +
                    "Open /reinforce to start.",
                "Building something big? Use /rf to reinforce every block as you place it.",
                "Use /ri, then hit a block to see who it's reinforced to and how strong it still is.",
                "Normal chat only reaches players near you. Use /c <group> <message> to reach your group anywhere.",
                "Want to share only part of your town with someone? " +
                    "Create a subgroup in /groups and invite them to that.",
                "Place and reinforce a Sentry to hear about strangers on your land. See yours in /surveillance.",
                "An Aegis stops other groups from building or reinforcing on your land. See yours in /aegis.",
                "Raiding, stealing and betrayal are part of the game. Cheating and harassment aren't. " +
                    "Read the rules at civhorizons.net.",
                "Found a bug, or have an idea? Tell us in our Discord. We read all of it.",
                "Horizons is in alpha, and the world may be reset. We'll announce any reset ahead of time.",
            )

            val CODEC: BuilderCodec<Announcements> =
                BuilderCodec.builder(Announcements::class.java, ::Announcements)
                    .append(KeyedCodec("Enabled", Codec.BOOLEAN),
                        { config, enabled -> config.enabled = enabled },
                        { it.enabled },
                    ).add()
                    .append(KeyedCodec("IntervalMinutes", Codec.INTEGER),
                        { config, minutes -> config.intervalMinutes = minutes },
                        { it.intervalMinutes },
                    ).add()
                    .append(KeyedCodec("Messages", Codec.STRING_ARRAY),
                        { config, messages -> config.messages = messages.toList() },
                        { it.messages.toTypedArray() },
                    ).add()
                    .build()
        }
    }
}
