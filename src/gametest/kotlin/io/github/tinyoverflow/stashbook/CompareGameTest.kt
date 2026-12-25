package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.stashbook.client.book.BookScreen
import io.github.tinyoverflow.stashbook.client.book.BookScreen.Tab
import io.github.tinyoverflow.stashbook.client.book.SettingsPage
import io.github.tinyoverflow.stashbook.client.skin.Design
import io.github.tinyoverflow.stashbook.client.skin.Skins
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext

/** Fotografiert das Buch für den Vergleich mit tools/CompareShots.java. */
class CompareGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.worldBuilder().create().use {
            for (design in Design.entries) {
                Skins.design = design
                shoot(context, "compare-${design.name.lowercase()}")
            }
        }
        Skins.design = Design.LIGHT
    }

    private fun shoot(context: ClientGameTestContext, prefix: String) {
        context.window(1680, 944, 4)
        context.openBook()
        context.shot("$prefix-grid")
        context.openBook()
        context.input.typeChars("kupfer")
        context.waitTick()
        context.shot("$prefix-list")
        context.point(BookScreen.CONTENTS_BUTTON.centerX, BookScreen.CONTENTS_BUTTON.centerY)
        context.shot("$prefix-hover")
        context.click(BookScreen.CONTENTS_BUTTON.centerX, BookScreen.CONTENTS_BUTTON.centerY)
        context.input.setCursorPos(1.0, 1.0)
        context.shot("$prefix-contents")
        for (tab in listOf(Tab.CATEGORIES, Tab.CONTAINERS, Tab.STATISTICS, Tab.SETTINGS)) {
            context.click(BookScreen.tabArea(tab).centerX, BookScreen.tabArea(tab).centerY)
            context.input.setCursorPos(1.0, 1.0)
            if (tab != Tab.SETTINGS) context.shot("$prefix-${tab.name.lowercase()}")
        }
        for (category in SettingsPage.Category.entries) {
            context.category(category)
            context.shot("$prefix-settings-${category.name.lowercase()}")
        }

        context.openBook()
        context.point(100.0, 100.0)
        context.input.scroll(-2.0)
        context.input.setCursorPos(1.0, 1.0)
        context.shot("$prefix-scrolled")

        context.window(640, 480, 2)
        context.openBook()
        context.shot("$prefix-small")
    }

    /** Ohne Fokus, sonst hängt der blinkende Textcursor vom Zeitpunkt ab. */
    private fun ClientGameTestContext.shot(name: String) {
        book { it.focused = null }
        waitTick()
        takeScreenshot(name)
    }
}
