package net.civhorizons.horizons.menu.sandbox

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.menu.MenuModule
import net.civhorizons.horizons.menu.MenuTab
import net.civhorizons.horizons.menu.menuTranslation
import net.civhorizons.horizons.menu.ui.BaseMenuPage
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction

/**
 * Throwaway tabs for trying out the menu: a click counter and a text field that echoes into the status line.
 * There are two, so switching between tabs can be tried; both use this page.
 * Safe to change or delete; remove the [register] call to hide them.
 *
 * @param tabId the tab this page is shown under, [TAB_ONE] or [TAB_TWO]
 */
class SandboxPage(playerRef: PlayerRef, private val tabId: String) : BaseMenuPage(playerRef, tabId) {

    // Lives as long as the page; switching tabs starts a new page and resets it
    private var clicks = 0

    override fun buildPage(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendBody(commands, "Pages/Sandbox/SandboxPage.ui")
        commands.set("#Heading.Text", menuTranslation("$tabId.title"))
        commands.set("#Intro.Text", menuTranslation("sandbox.intro"))
        commands.set("#ClickButton.Text", menuTranslation("sandbox.click"))
        commands.set("#EchoInput.PlaceholderText", menuTranslation("sandbox.echo.placeholder"))
        commands.set("#EchoButton.Text", menuTranslation("sandbox.echo"))
        commands.set("#Counter.Text", clicks.toString())

        events.bindAction("#ClickButton", CLICK)
        events.bindAction("#EchoButton", ECHO, capture = "#EchoInput.Value")
    }

    override fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        when (data.action) {
            CLICK -> {
                clicks++
                val commands = UICommandBuilder()
                commands.set("#Counter.Text", clicks.toString())
                sendUpdate(commands, false)
            }
            ECHO -> showStatus(Message.raw(data.value.orEmpty().ifBlank { "(empty)" }))
        }
    }

    companion object {
        // Also the translation key prefix: sandbox.one.title
        const val TAB_ONE = "sandbox.one"
        const val TAB_TWO = "sandbox.two"

        private const val CLICK = "Click"
        private const val ECHO = "Echo"

        fun register(menu: MenuModule) {
            menu.register(MenuTab(TAB_ONE, menuTranslation("sandbox.one.title"), "Pages/Sandbox/SandboxTab.ui") {
                SandboxPage(it, TAB_ONE)
            })
            menu.register(MenuTab(TAB_TWO, menuTranslation("sandbox.two.title"), "Pages/Sandbox/SandboxTwoTab.ui") {
                SandboxPage(it, TAB_TWO)
            })
        }
    }
}
