package net.civhorizons.horizons.player

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.codec.codecs.array.ArrayCodec
import com.hypixel.hytale.server.core.inventory.ItemStack
import org.bson.BsonArray
import org.bson.BsonBoolean
import org.bson.BsonDocument
import org.bson.BsonString

class PlayerConfig(
    var welcome: WelcomeConfig = WelcomeConfig(),
) {
    companion object {
        val CODEC: BuilderCodec<PlayerConfig> = BuilderCodec.builder(PlayerConfig::class.java, ::PlayerConfig)
            .append(KeyedCodec("Welcome", WelcomeConfig.CODEC),
                { config, welcome -> config.welcome = welcome },
                { it.welcome },
            ).add()
            .build()
    }
}

class WelcomeConfig(
    // Whether new players are given the welcome book
    var enabled: Boolean = true,
    // The item the welcome book is written into. It needs Books and Papers, which reads and shows the book.
    var bookItem: String = DEFAULT_BOOK_ITEM,
    var book: WelcomeBook = WelcomeBook(),
) {
    /**
     * The welcome book for [playerName], written into [bookItem] and signed so it can't be edited, or null if no item
     * is set.
     */
    fun bookItemStack(playerName: String): ItemStack? = bookItem.takeIf { it.isNotBlank() }
        ?.let { ItemStack(it, 1, BsonDocument(BOOK_DATA, book.toBookData(playerName))) }

    companion object {
        // Where Books and Papers keeps a book's text in the item's metadata
        const val BOOK_DATA = "BookAndPapers_BookData"

        const val DEFAULT_BOOK_ITEM = "Horizons_Welcome_Book"

        val CODEC: BuilderCodec<WelcomeConfig> = BuilderCodec.builder(WelcomeConfig::class.java, ::WelcomeConfig)
            .append(KeyedCodec("Enabled", Codec.BOOLEAN),
                { config, enabled -> config.enabled = enabled },
                { it.enabled },
            ).add()
            .append(KeyedCodec("BookItem", Codec.STRING),
                { config, item -> config.bookItem = item },
                { it.bookItem },
            ).add()
            .append(KeyedCodec("Book", WelcomeBook.CODEC),
                { config, book -> config.book = book },
                { it.book },
            ).add()
            .build()
    }
}

/**
 * The book new players are given. `{playerName}` anywhere in it becomes the player's name. Page text takes Books and
 * Papers' tags: `<b>`, `<i>`, `<m>` and
 * `<color is="#rrggbb">`.
 */
class WelcomeBook(
    var title: String = "Welcome, $PLAYER_NAME!",
    var author: String = "Horizons",
    var pages: List<WelcomeBookPage> = DEFAULT_PAGES,
) {
    /**
     * The book as Books and Papers stores it, signed, written for [playerName].
     */
    fun toBookData(playerName: String): BsonDocument {
        fun text(value: String) = BsonString(value.replace(PLAYER_NAME, playerName))
        return BsonDocument()
            .append("Title", text(title))
            .append("Author", text(author))
            .append("Signed", BsonBoolean.TRUE)
            .append("Pages", BsonArray(pages.map {
                BsonDocument("Title", text(it.title)).append("Content", text(it.content))
            }))
    }

    companion object {
        const val PLAYER_NAME = "{playerName}"

        val DEFAULT_PAGES = listOf(
            WelcomeBookPage(
                "Welcome, $PLAYER_NAME!",
                listOf(
                    paragraphs(
                        """
                        Horizons is a <b>civilization server</b>: a shared world where players found towns and
                        nations, make their own laws, trade, and go to war. You protect what's yours yourself, with
                        locks, walls and allies.
                        """,
                    ),
                    listOf(
                        "It's a fresh take on the genre, built on three promises:",
                        "<b>Simple rules, fair play.</b>",
                        "<b>Community first.</b>",
                        "<b>Radical transparency.</b>",
                    ).joinToString("\n"),
                    "Thank you for helping us test it!",
                ).joinToString("\n\n"),
            ),
            WelcomeBookPage(
                "This Is an Alpha",
                paragraphs(
                    """
                    Horizons is still being built. Expect bugs, missing features, and changes to how things work as
                    we go, including balance changes to costs, strengths and recipes.

                    <b>The world may be reset.</b> Don't get too attached to anything you build yet. We'll announce
                    any reset ahead of time.

                    The server may restart or go down without warning while we fix things.

                    Your feedback shapes what comes next, so tell us what you think!
                    """,
                ),
            ),
            WelcomeBookPage(
                "Bugs and Feedback",
                paragraphs(
                    """
                    Found a bug? Report it through the report option in our Discord.

                    <b>Please don't exploit bugs.</b> Reporting them helps everyone.

                    Ideas, complaints and suggestions go there too. We read all of it.
                    """,
                ),
            ),
            WelcomeBookPage(
                "Quick Start",
                listOf(
                    "Played a civ server before? Each of these opens the Horizons menu on its tab:",
                    listOf(
                        "<b>/groups</b> Groups, members, roles and invites",
                        "<b>/reinforce</b> Reinforcement modes and materials",
                        "<b>/aegis</b> Your groups' Aegis",
                        "<b>/surveillance</b> Your Sentries and Sentinels",
                    ).joinToString("\n"),
                    "<b>/c [group]</b> switches your chat to a group; <b>/c</b> goes back to local chat.",
                ).joinToString("\n\n"),
            ),
        )

        /**
         * Lines of [text] joined into paragraphs, which are separated by a blank line.
         */
        private fun paragraphs(text: String): String =
            text.trimIndent().split("\n\n").joinToString("\n\n") { it.replace('\n', ' ') }

        val CODEC: BuilderCodec<WelcomeBook> = BuilderCodec.builder(WelcomeBook::class.java, ::WelcomeBook)
            .append(KeyedCodec("Title", Codec.STRING),
                { book, title -> book.title = title },
                { it.title },
            ).add()
            .append(KeyedCodec("Author", Codec.STRING),
                { book, author -> book.author = author },
                { it.author },
            ).add()
            .append(KeyedCodec("Pages", ArrayCodec(WelcomeBookPage.CODEC) { arrayOfNulls<WelcomeBookPage>(it) }),
                { book, pages -> book.pages = pages.filterNotNull() },
                { it.pages.toTypedArray() },
            ).add()
            .build()
    }
}

class WelcomeBookPage(var title: String = "", var content: String = "") {
    companion object {
        val CODEC: BuilderCodec<WelcomeBookPage> = BuilderCodec.builder(WelcomeBookPage::class.java, ::WelcomeBookPage)
            .append(KeyedCodec("Title", Codec.STRING),
                { page, title -> page.title = title },
                { it.title },
            ).add()
            .append(KeyedCodec("Content", Codec.STRING),
                { page, content -> page.content = content },
                { it.content },
            ).add()
            .build()
    }
}
