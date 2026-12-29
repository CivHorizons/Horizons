package net.civhorizons.horizons.moderation

import com.hypixel.hytale.codec.ExtraInfo
import net.civhorizons.horizons.moderation.ModerationConfig.OffenseConfig
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Penalty
import org.bson.BsonDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.days

class ModerationConfigTest {

    private fun config(vararg penalties: String) =
        ModerationConfig(mapOf("Spam" to OffenseConfig("Spamming", arrayOf(BanScope.DISCORD), arrayOf(*penalties))))

    @Test
    fun `penalties are read in order`() {
        val penalties = listOf(
            Penalty.Warning, Penalty.TemporaryBan(1.days), Penalty.TemporaryBan(30.days), Penalty.PermanentBan,
        )

        assertEquals(
            mapOf("Spam" to Offense("Spam", "Spamming", setOf(BanScope.DISCORD), penalties)),
            config("Warning", "1 day", "30 days", "permanent").readOffenses(),
        )
    }

    @Test
    fun `an offense without penalties, or with one that makes no sense, can't be used`() {
        assertFailsWith<IllegalArgumentException> { config().readOffenses() }
        listOf("", "0 days", "-7 days", "7", "Forever").forEach {
            assertFailsWith<IllegalArgumentException>(it) { config(it).readOffenses() }
        }
    }

    @Test
    fun `an offense with a missing or misspelled scope can't be used`() {
        listOf("", """"Scopes": [],""", """"Scopes": ["GameAndDiscrd"],""").forEach { scope ->
            val json = """{"Offenses": {"Spam": {"Name": "Spamming", $scope "Penalties": ["Warning"]}}}"""
            assertFails(json) {
                checkNotNull(ModerationConfig.CODEC.decode(BsonDocument.parse(json), ExtraInfo())).readOffenses()
            }
        }
    }

    @Test
    fun `the default offenses are the same after being saved and loaded`() {
        val defaults = ModerationConfig()
        val saved = ModerationConfig.CODEC.encode(defaults, ExtraInfo())
        val loaded = checkNotNull(ModerationConfig.CODEC.decode(saved, ExtraInfo()))

        assertEquals(defaults.readOffenses().toList(), loaded.readOffenses().toList())
    }
}
