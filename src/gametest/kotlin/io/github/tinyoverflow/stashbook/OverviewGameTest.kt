package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.bookbinder.api.Design
import io.github.tinyoverflow.bookbinder.api.Skins
import io.github.tinyoverflow.stashbook.client.ItemCategories
import io.github.tinyoverflow.stashbook.client.Settings
import io.github.tinyoverflow.stashbook.client.book.BookScreen
import io.github.tinyoverflow.stashbook.client.book.BookScreen.Tab
import io.github.tinyoverflow.stashbook.client.book.ContentsPage
import io.github.tinyoverflow.stashbook.client.book.StatisticsPage
import io.github.tinyoverflow.stashbook.core.ItemKey
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
import net.minecraft.world.item.CreativeModeTabs

/** Startansicht, Kategorien und Statistik. */
class OverviewGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.worldBuilder().adjustSettings { it.setAllowCommands(true) }.create().use { game -> creativeSearchAfterModeChange(context, game) }
        context.worldBuilder().create().use { game ->
            context.window(1680, 944, 4)
            game.server.runCommand("gamemode creative @a")
            context.waitFor { it.player!!.isCreative }
            for (design in Design.entries) {
                Skins.setDesign(design)
                for (tab in listOf(Tab.SEARCH, Tab.CATEGORIES, Tab.STATISTICS)) {
                    open(context, tab)
                    context.takeScreenshot("overview-${tab.name.lowercase()}-${design.name.lowercase()}")
                }
            }
            Skins.setDesign(Design.LIGHT)
            grid(context)
            categories(context)
            statistics(context)
            creativeSearchStillWorks(context)
        }
    }

    private fun open(context: ClientGameTestContext, tab: Tab) {
        context.openBook()
        context.click(BookScreen.tabArea(tab).centerX, BookScreen.tabArea(tab).centerY)
        context.input.setCursorPos(1.0, 1.0)
        context.waitTick()
    }

    private fun grid(context: ClientGameTestContext) {
        open(context, Tab.SEARCH)
        // Zweite Zeile, dritte Spalte bei sechs Spalten.
        context.click(14.0 + 2 * 28 + 14, 48.0 + 29 + 14)
        context.book { check(it.selected == it.results[8].item) { "Raster trifft ${it.selected}" } }
    }

    private fun categories(context: ClientGameTestContext) {
        open(context, Tab.CATEGORIES)
        context.book { book ->
            val groups = book.categories.groups
            check(groups.size > 3 && groups.map { it.count } == groups.map { it.count }.sortedDescending()) { "Gruppen: ${groups.map { it.count }}" }
            check(groups.all { group -> group.items.map { it.count } == group.items.map { it.count }.sortedDescending() }) { "Innen nicht nach Menge" }
            check(groups.sumOf { it.items.size } == book.results.size) { "Gegenstände fehlen" }
            check(groups.none { it.key == null }) { "Ohne Gruppe: ${groups.last().items}" }
            check(ItemCategories.of(ItemKey("fremd:ding")) == null) { "Unbekanntes Item hat eine Gruppe" }
            check(book.located == null) { "Fundorte schon offen" }
        }
        context.point(290.0, 100.0)
        context.input.scroll(-2.0)
        context.waitTick()
        context.book { check(it.categories.rightScroll.offset > 0 && it.categories.leftScroll.offset == 0) { "Rechte Liste scrollt nicht" } }

        context.click(100.0, 30.0 + 18 + 9)
        context.book { check(it.categories.selected === it.categories.groups[1] && it.categories.rightScroll.offset == 0) { "Zweite Gruppe" } }
        context.click(290.0, 30.0 + 9)
        context.input.setCursorPos(1.0, 1.0)
        context.takeScreenshot("overview-categories-places")
        context.book { check(it.located == it.categories.groups[1].items[0].item) { "Fundorte von ${it.located}" } }
        context.click(BookScreen.CONTENTS_BUTTON.centerX, BookScreen.CONTENTS_BUTTON.centerY)
        context.book { check(it.opened != null) { "Inhalt öffnet nicht" } }
        // Entfernen führt zurück zu den Fundorten derselben Gruppe.
        repeat(2) { context.click(ContentsPage.REMOVE_BUTTON.centerX, ContentsPage.REMOVE_BUTTON.centerY) }
        context.book { check(it.opened == null && it.categories.selected != null) { "Nach dem Entfernen: ${it.opened}" } }
        open(context, Tab.CATEGORIES)
        context.click(290.0, 30.0 + 9)
        context.click(BookScreen.BACK_BUTTON.centerX, BookScreen.BACK_BUTTON.centerY)
        context.book { check(it.located == null) { "Zurück wirkt nicht" } }
    }

    private fun statistics(context: ClientGameTestContext) {
        open(context, Tab.STATISTICS)
        context.book { book ->
            check(book.statistics.most.map { it.item } == book.results.take(4).map { it.item }) { "Meiste: ${book.statistics.most}" }
            check(book.statistics.least.first() == book.results.last()) { "Wenigste: ${book.statistics.least}" }
        }
        val least = StatisticsPage.leastArea(0)
        context.click(least.centerX, least.centerY)
        context.book { check(it.located == it.results.last().item) { "Fundorte von ${it.located}" } }
        context.click(BookScreen.BACK_BUTTON.centerX, BookScreen.BACK_BUTTON.centerY)
        val recent = StatisticsPage.recentArea(1)
        context.click(recent.centerX, recent.centerY)
        context.book { check(it.opened?.id == it.statistics.recent[1].container.id) { "Geöffnet: ${it.opened}" } }
    }

    /** Buch im Überlebensmodus, danach zum ersten Mal das Kreativmenü mit Operator-Items. */
    private fun creativeSearchAfterModeChange(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.onClient { it.options.operatorItemsTab().set(true) }
        game.server.runCommand("gamemode survival @a")
        context.waitFor { !it.player!!.isCreative }
        open(context, Tab.CATEGORIES)
        context.closeScreen()
        game.server.runCommand("gamemode creative @a")
        context.waitFor { it.player!!.isCreative && it.player!!.canUseGameMasterBlocks() }
        creativeSearchStillWorks(context)
        context.onClient { it.options.operatorItemsTab().set(false) }
    }

    /** Das Buch baut die Gruppen des Kreativmenüs auf. Dessen eigene Suche muss danach noch alles finden. */
    private fun creativeSearchStillWorks(context: ClientGameTestContext) {
        context.closeScreen()
        context.setScreen {
            val client = Minecraft.getInstance()
            CreativeModeInventoryScreen(client.player!!, client.connection!!.enabledFeatures(), client.options.operatorItemsTab().get())
        }
        context.waitTicks(2)
        context.onClient { client ->
            val found = client.connection!!.searchTrees().creativeNameSearch().search("diamant")
            check(found.isNotEmpty()) { "Kreativsuche ist leer" }
            check(CreativeModeTabs.searchTab().displayItems.isNotEmpty()) { "Kreativmenü ist leer" }
        }
        context.closeScreen()
    }
}
