package io.github.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.Design
import io.github.tinyoverflow.bookbinder.api.Skins
import io.github.tinyoverflow.stashbook.client.BookmarkButton
import io.github.tinyoverflow.stashbook.client.Session
import io.github.tinyoverflow.stashbook.client.Settings
import io.github.tinyoverflow.stashbook.client.StashStore
import io.github.tinyoverflow.stashbook.client.WorldProbe
import io.github.tinyoverflow.stashbook.client.book.BookScreen
import io.github.tinyoverflow.stashbook.client.book.BookScreen.Tab
import io.github.tinyoverflow.stashbook.client.book.DataPage
import io.github.tinyoverflow.stashbook.client.book.SettingsPage
import io.github.tinyoverflow.stashbook.client.book.SettingsPage.Category
import io.github.tinyoverflow.stashbook.client.book.WorldsPage
import io.github.tinyoverflow.stashbook.core.BlockPoint
import io.github.tinyoverflow.stashbook.core.StorageKind
import kotlin.io.path.name
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files

/** Kategorien, Welten und Löschen. */
class SettingsGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.worldBuilder().create().use { game ->
            context.platform(game)
            context.window(1680, 944, 4)
            screenshots(context)
            hiddenBookmark(context, game)
            sortRange(context)
            renameWorld(context)
            deleteWorld(context)
            deleteAll(context)
            storedOnDisk(context, game)
        }
    }

    private fun open(context: ClientGameTestContext, category: Category) {
        context.openBook()
        context.click(BookScreen.tabArea(Tab.SETTINGS).centerX, BookScreen.tabArea(Tab.SETTINGS).centerY)
        context.category(category)
    }

    private fun click(context: ClientGameTestContext, area: Area) = context.click(area.centerX, area.centerY)

    private fun screenshots(context: ClientGameTestContext) {
        for (category in Category.entries) {
            open(context, category)
            context.book { check(it.settings.category == category) { "Offen: ${it.settings.category}" } }
            context.takeScreenshot("settings-${category.name.lowercase()}")
        }
        for (design in listOf(Design.DARK, Design.PACK)) {
            Skins.setDesign(design)
            open(context, Category.WORLDS)
            context.takeScreenshot("settings-worlds-${design.name.lowercase()}")
        }
        Skins.setDesign(Design.LIGHT)
    }

    private fun hiddenBookmark(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.place(game, 2, 0, "minecraft:chest")
        fun shown(expected: Boolean) {
            context.openAt(2, 0)
            context.onClient { client ->
                val found = Screens.getWidgets(client.gui.screen()!!).any { it is BookmarkButton }
                check(found == expected) { "Lesezeichen sichtbar: $found" }
            }
            context.closeContainer()
        }
        shown(true)
        open(context, Category.CAPTURE)
        click(context, SettingsPage.BOOKMARK_BUTTON)
        context.onClient {
            Settings.load()
            check(!Settings.showBookmark && !Settings.autoTrack) { "Nicht gespeichert" }
        }
        context.closeScreen()
        shown(false)
        context.onClient { Settings.showBookmark = true; Settings.save() }
    }

    private fun sortRange(context: ClientGameTestContext) {
        open(context, Category.MARKING)
        click(context, SettingsPage.SORT_BUTTON)
        context.onClient {
            Settings.load()
            check(Settings.sortAll) { "Alle Kisten nicht gespeichert" }
        }
        context.input.setCursorPos(1.0, 1.0)
        context.takeScreenshot("settings-marking-all")
        click(context, SettingsPage.SORT_BUTTON)
        for (expected in listOf(128, null, 32, 64)) {
            click(context, SettingsPage.RANGE_BUTTON)
            context.onClient {
                Settings.load()
                check(Settings.sortRange == expected) { "Reichweite: ${Settings.sortRange} statt $expected" }
            }
        }
        context.closeScreen()
    }

    private fun renameWorld(context: ClientGameTestContext) {
        open(context, Category.WORLDS)
        context.input.typeChars("verirrt")
        context.waitTick()
        context.book { check(it.settings.worlds.field.value.isEmpty()) { "Feld nimmt ohne Klick Eingaben an" } }
        // Zweite Zeile: der Nether.
        context.click(290.0, 28.0 + 22 + 11)
        context.book { check(it.settings.worlds.selected == it.settings.worlds.worlds[1]) { "Auswahl: ${it.settings.worlds.selected}" } }
        click(context, WorldsPage.NAME_FIELD)
        context.input.typeChars("Tiefe Hölle")
        context.waitTick()
        context.input.setCursorPos(1.0, 1.0)
        context.takeScreenshot("settings-worlds-named")
        click(context, BookScreen.tabArea(Tab.CONTAINERS))
        context.input.setCursorPos(1.0, 1.0)
        context.book { book ->
            check(book.containers.titles.contains("Tiefe Hölle")) { "Überschriften: ${book.containers.titles}" }
        }
        context.takeScreenshot("containers-named")
        click(context, BookScreen.tabArea(Tab.SETTINGS))
        context.click(290.0, 28.0 + 22 + 11)
        click(context, WorldsPage.NAME_FIELD)
        repeat(12) { context.input.pressKey(InputConstants.KEY_BACKSPACE) }
        context.waitTick()
        click(context, BookScreen.tabArea(Tab.CONTAINERS))
        context.book { check("Nether" in it.containers.titles) { "Vorschlag fehlt: ${it.containers.titles}" } }
    }

    private fun deleteWorld(context: ClientGameTestContext) {
        open(context, Category.WORLDS)
        context.click(290.0, 28.0 + 22 + 11)
        val before = context.computeOnClient<Int, RuntimeException> { (it.gui.screen() as BookScreen).stock.size }
        click(context, WorldsPage.DELETE_BUTTON)
        context.book { check(it.stock.size == before) { "Ohne Rückfrage gelöscht" } }
        context.takeScreenshot("settings-worlds-confirm")
        // Eine andere Auswahl verwirft die Rückfrage.
        context.click(290.0, 28.0 + 11)
        click(context, WorldsPage.DELETE_BUTTON)
        context.book { check(it.stock.size == before) { "Rückfrage gilt für die falsche Welt" } }
        context.click(290.0, 28.0 + 22 + 11)
        repeat(2) { click(context, WorldsPage.DELETE_BUTTON) }
        context.book { book ->
            check(book.stock.size < before && book.settings.worlds.worlds.size == 1) { "Nicht gelöscht: ${book.settings.worlds.worlds}" }
            check(book.stock.any { it.kind == StorageKind.ENDER_CHEST }) { "Endertruhe gelöscht" }
        }
    }

    private fun deleteAll(context: ClientGameTestContext) {
        open(context, Category.DATA)
        click(context, DataPage.DELETE_BUTTON)
        context.book { check(!it.isEmpty) { "Ohne Rückfrage gelöscht" } }
        context.takeScreenshot("settings-data-confirm")
        click(context, DataPage.DELETE_BUTTON)
        context.book { check(it.isEmpty) { "Nicht gelöscht" } }
        click(context, BookScreen.tabArea(Tab.SEARCH))
        context.book { check(it.results.isEmpty() && it.selected == null) { "Suche zeigt noch ${it.results.size}" } }
    }

    /** Mit dem echten Bestand: Name und Löschen kommen in der Datei an. */
    private fun storedOnDisk(context: ClientGameTestContext, game: TestSingleplayerContext) {
        val folder = FabricLoader.getInstance().gameDir.resolve("stashbook").resolve("servers")
        fun saved() = StashStore(folder).load(Session.stash!!.state.server).state
        context.onClient { Settings.autoTrack = true }
        context.openAt(2, 0)
        context.closeContainer()
        context.onClient { Settings.autoTrack = false }
        fun openReal(category: Category) {
            context.setScreen { BookScreen(Session.stash!!, WorldProbe.current!!, BlockPoint(0, 64, 0), Session) }
            context.waitTick()
            click(context, BookScreen.tabArea(Tab.SETTINGS))
            context.category(category)
        }
        openReal(Category.WORLDS)
        click(context, WorldsPage.NAME_FIELD)
        context.input.typeChars("Basis")
        context.waitTick()
        context.onClient {
            Session.flush()
            check(saved().worlds.single { world -> world.key == WorldProbe.current }.name == "Basis") { "${saved().worlds}" }
            check(saved().containers.size == 1) { "${saved().containers}" }
        }
        // Auch Sicherungen anderer Testwelten liegen hier. Verschwinden darf nur die eigene.
        fun backups() = Files.list(folder).use { files -> files.map { it.name }.filter { it.endsWith(".bak") }.toList().toSet() }
        val before = backups()
        openReal(Category.DATA)
        repeat(2) { click(context, DataPage.DELETE_BUTTON) }
        context.onClient {
            Session.flush()
            check(saved().containers.isEmpty() && saved().worlds.single().name == null) { "${saved()}" }
            val gone = before - backups()
            check(gone.size == 1 && gone.single().startsWith("singleplayer_")) { "Vorher $before, verschwunden: $gone" }
            check(StashStore(folder).load(Session.stash!!.state.server).problem == null) { "Neuer Stand nicht lesbar" }
        }
        context.closeScreen()
    }
}

internal fun ClientGameTestContext.category(category: Category) {
    val area = SettingsPage.area(category)
    click(area.centerX, area.centerY)
    input.setCursorPos(1.0, 1.0)
    waitTick()
}
