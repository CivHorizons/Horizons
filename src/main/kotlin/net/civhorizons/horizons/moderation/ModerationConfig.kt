package net.civhorizons.horizons.moderation

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.codec.codecs.EnumCodec
import com.hypixel.hytale.codec.codecs.array.ArrayCodec
import com.hypixel.hytale.codec.codecs.map.MapCodec
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Penalty
import kotlin.time.Duration.Companion.days

class ModerationConfig(
    // Standard offenses, by the id they're saved with. The website's rules page lists the same ones for players, so
    // change both together.
    var offenses: Map<String, OffenseConfig> = DEFAULT_OFFENSES,
    // Where banned players are told to appeal. Leave it empty to not mention appeals. The Discord bot's messages always
    // name the default one
    var appealUrl: String = DEFAULT_APPEAL_URL,
) {
    /**
     * The configured offenses by id, in the same order. Throws if one of them can't be used.
     */
    fun readOffenses(): Map<String, Offense> = offenses.mapValues { (id, config) ->
        require(config.penalties.isNotEmpty()) { "Offense $id has no penalties" }
        require(config.scopes.isNotEmpty()) { "Offense $id has no scopes" }
        Offense(id, config.name.ifBlank { id }, config.scopes.toSet(), config.penalties.map { readPenalty(id, it) })
    }

    private fun readPenalty(offense: String, text: String): Penalty = when {
        text.equals(WARNING, ignoreCase = true) -> Penalty.Warning
        text.equals(PERMANENT, ignoreCase = true) -> Penalty.PermanentBan
        else -> {
            val days = DAYS.matchEntire(text)?.groupValues?.get(1)?.toInt()
            require(days != null && days > 0) {
                "Offense $offense has the penalty '$text'. Use '$WARNING', '$PERMANENT' or a length such as '$WEEK'."
            }
            Penalty.TemporaryBan(days.days)
        }
    }

    /**
     * A standard offense.
     *
     * @param name as shown to players
     * @param scopes what its bans can keep the player out of. With several, staff pick one for each ban.
     * @param penalties from the first step to the last: "Warning", a ban's length such as "7 days", or "Permanent"
     */
    class OffenseConfig(
        var name: String = "",
        var scopes: Array<BanScope> = emptyArray(),
        var penalties: Array<String> = emptyArray(),
    ) {
        companion object {
            private val SCOPES_CODEC = ArrayCodec(EnumCodec(BanScope::class.java)) { arrayOfNulls<BanScope>(it) }

            val CODEC: BuilderCodec<OffenseConfig> = BuilderCodec.builder(OffenseConfig::class.java, ::OffenseConfig)
                .append(KeyedCodec("Name", Codec.STRING),
                    { offense, name -> offense.name = name },
                    { it.name },
                ).add()
                .append(KeyedCodec("Scopes", SCOPES_CODEC),
                    { offense, scopes -> offense.scopes = scopes },
                    { it.scopes },
                ).add()
                .append(KeyedCodec("Penalties", Codec.STRING_ARRAY),
                    { offense, penalties -> offense.penalties = penalties },
                    { it.penalties },
                ).add()
                .build()
        }
    }

    companion object {
        const val DEFAULT_APPEAL_URL = "https://civhorizons.net/appeal"

        private const val WARNING = "Warning"
        private const val WEEK = "7 days"
        private const val MONTH = "30 days"
        private const val PERMANENT = "Permanent"

        private val DAYS = Regex("""(\d{1,5}) days?""", RegexOption.IGNORE_CASE)

        private fun game(name: String, vararg penalties: String) =
            OffenseConfig(name, arrayOf(BanScope.GAME), arrayOf(*penalties))

        private fun gameAndDiscord(name: String, vararg penalties: String) =
            OffenseConfig(name, arrayOf(BanScope.GAME_AND_DISCORD), arrayOf(*penalties))

        val DEFAULT_OFFENSES: Map<String, OffenseConfig>
            get() = linkedMapOf(
                "InappropriateContent" to OffenseConfig(
                    "Inappropriate content",
                    arrayOf(BanScope.GAME, BanScope.DISCORD, BanScope.GAME_AND_DISCORD),
                    arrayOf(WARNING, WEEK, MONTH, PERMANENT),
                ),
                "DeliberateLag" to game("Causing lag on purpose", WARNING, WEEK, MONTH, PERMANENT),
                "Harassment" to gameAndDiscord("Harassment or sexual comments", WARNING, WEEK, MONTH, PERMANENT),
                "MultipleAccounts" to game("Playing on more than one account", WARNING, WEEK, MONTH, PERMANENT),
                "AccountSharing" to game("Account sharing", WEEK, MONTH, PERMANENT),
                "ExploitingBugs" to game("Exploiting bugs", WEEK, MONTH, PERMANENT),
                "HateSpeech" to gameAndDiscord("Hate speech", MONTH, PERMANENT),
                "Cheating" to game("Cheating", MONTH, PERMANENT),
                "ThreatsAndDoxxing" to
                    gameAndDiscord("Threats against real people, or sharing private information", PERMANENT),
                "BanEvasion" to gameAndDiscord("Evading a ban", PERMANENT),
                "AttackingTheServer" to gameAndDiscord("Attacking the server", PERMANENT),
            )

        val CODEC: BuilderCodec<ModerationConfig> = BuilderCodec
            .builder(ModerationConfig::class.java, ::ModerationConfig)
            .append(KeyedCodec("Offenses", MapCodec(OffenseConfig.CODEC, ::LinkedHashMap)),
                { config, offenses -> config.offenses = offenses },
                { it.offenses },
            ).add()
            .append(KeyedCodec("AppealUrl", Codec.STRING),
                { config, url -> config.appealUrl = url },
                { it.appealUrl },
            ).add()
            .build()
    }
}
