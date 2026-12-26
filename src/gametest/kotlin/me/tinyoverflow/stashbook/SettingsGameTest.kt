package me.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.bookbinder.api.Design
import me.tinyoverflow.bookbinder.internal.Config
import me.tinyoverflow.bookbinder.api.settings.BookbinderSettings
import me.tinyoverflow.bookbinder.api.widget.EntryView
import me.tinyoverflow.bookbinder.api.widget.SettingRow
import me.tinyoverflow.bookbinder.api.widget.TextInput
import me.tinyoverflow.stashbook.client.BookmarkButton
import me.tinyoverflow.stashbook.client.Session
import me.tinyoverflow.stashbook.client.Settings
import me.tinyoverflow.stashbook.client.SortView
import me.tinyoverflow.stashbook.client.Sorting
import me.tinyoverflow.stashbook.client.StashStore
import me.tinyoverflow.stashbook.client.WorldProbe
import me.tinyoverflow.stashbook.client.book.BookScreen
import me.tinyoverflow.stashbook.client.book.BookScreen.Tab
import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.Capture
import me.tinyoverflow.stashbook.core.Place
import me.tinyoverflow.stashbook.core.StashState
import me.tinyoverflow.stashbook.core.StorageKind
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.gui.screens.TitleScreen
import java.nio.file.Files
import kotlin.io.path.name

/** Das Kapitel von Stashbook im gemeinsamen Buch mit den Einstellungen: Werte, Welten und Löschen, mit dem echten Bestand. */
class SettingsGameTest : FabricClientGameTest {
    private val folder = FabricLoader.getInstance().gameDir.resolve("stashbook").resolve("servers")

    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.window(1920, 1080, 3)
        withoutWorld(context)
        context.worldBuilder().create().use { game ->
            context.platform(game)
            hiddenBookmark(context, game)
            sorting(context)
            fillStock(context)
            screenshots(context)
            renameWorld(context)
            deleteWorld(context)
            deleteAll(context)
        }
    }

    /** Das echte Buch auf dem Reiter mit den Behältern, dahinter die Einstellungen. */
    private fun open(context: ClientGameTestContext, category: Category) {
        context.setScreen { BookScreen(Session.stash!!, WorldProbe.current!!, FAR, Session) }
        context.waitTick()
        context.openTab(Tab.CONTAINERS)
        context.openSettings(category)
    }

    /** Zurück in dasselbe Buch. */
    private fun back(context: ClientGameTestContext) {
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        context.waitTicks(2)
        context.book { check(it.tab.id == Tab.CONTAINERS.id) { "Zurück auf ${it.tab.id}" } }
    }

    private fun withoutWorld(context: ClientGameTestContext) {
        context.setScreen { BookbinderSettings.createScreen(TitleScreen(), "stashbook") }
        context.waitTick()
        context.openCategory(Category.WORLDS)
        context.takeScreenshot("settings-no-world")
        check(context.settings(TextInput::class.java).isEmpty()) { "Welten ohne Welt" }
        context.openCategory(Category.CAPTURE)
        check(context.settings(SettingRow::class.java).size == 2) { "Schalter fehlen im Hauptmenü" }
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        context.waitForScreen(TitleScreen::class.java)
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
        context.click(context.areaOf(context.setting<SettingRow>(1)))
        context.onClient {
            Settings.load()
            check(!Settings.showBookmark && !Settings.autoTrack) { "Nicht gespeichert" }
        }
        context.closeScreen()
        shown(false)
        context.onClient { Settings.showBookmark = true; Settings.save() }
    }

    private fun sorting(context: ClientGameTestContext) {
        open(context, Category.MARKING)
        context.choose(1, SortView.ALL.ordinal, SortView.entries.size)
        context.onClient {
            Settings.load()
            check(Settings.sortView == SortView.ALL) { "Alle Kisten nicht gespeichert" }
        }
        context.waitTicks(12)
        context.takeScreenshot("settings-marking-all")
        context.choose(1, SortView.INVENTORY.ordinal, SortView.entries.size)
        context.waitTicks(12)
        context.takeScreenshot("settings-marking-inventory")
        context.choose(1, SortView.BEST.ordinal, SortView.entries.size)
        for (expected in listOf(128, null, 32, 64)) {
            context.choose(2, Sorting.RANGES.indexOf(expected), Sorting.RANGES.size)
            context.onClient {
                Settings.load()
                check(Settings.sortRange == expected) { "Reichweite: ${Settings.sortRange} statt $expected" }
            }
        }
        context.closeScreen()
    }

    /** Weit weg vom Spieler, sonst fehlen die Behälter beim Nachsehen und werden vergessen. */
    private fun fillStock(context: ClientGameTestContext) = context.onClient {
        val world = WorldProbe.current!!
        for (container in DemoStock.containers(world, FAR)) {
            val place = container.places.firstOrNull() ?: Place(world, FAR)
            Session.stash!!.track(Capture(place, null, container.kind, container.name, container.size, container.slots, container.lastSeen))
        }
        Session.changed(Session.stash!!)
    }

    private fun screenshots(context: ClientGameTestContext) {
        for (category in Category.entries) {
            open(context, category)
            context.takeScreenshot("settings-${category.name.lowercase()}")
        }
        for (design in listOf(Design.DARK, Design.PACK)) {
            Config.get().setDesign(design)
            open(context, Category.WORLDS)
            context.takeScreenshot("settings-worlds-${design.name.lowercase()}")
        }
        Config.get().setDesign(Design.LIGHT)
        context.window(854, 480, 2)
        open(context, Category.WORLDS)
        context.takeScreenshot("settings-worlds-small")
        context.window(1920, 1080, 3)
    }

    private fun titles(context: ClientGameTestContext): List<String> =
        context.computeOnClient<List<String>, RuntimeException> { (it.gui.screen() as BookScreen).containers.titles }

    private fun renameWorld(context: ClientGameTestContext) {
        open(context, Category.WORLDS)
        chooseNether(context)
        context.click(context.areaOf(context.setting<TextInput>()))
        context.input.typeChars("Tiefe Hölle")
        context.waitTick()
        context.input.setCursorPos(1.0, 1.0)
        context.takeScreenshot("settings-worlds-named")
        back(context)
        check("Tiefe Hölle" in titles(context)) { "Überschriften: ${titles(context)}" }
        context.takeScreenshot("containers-named")
        saved(context) { state -> check(state.worlds.any { it.name == "Tiefe Hölle" }) { "${state.worlds}" } }

        context.openSettings(Category.WORLDS)
        chooseNether(context)
        context.click(context.areaOf(context.setting<TextInput>()))
        repeat(12) { context.input.pressKey(InputConstants.KEY_BACKSPACE) }
        context.waitTick()
        back(context)
        check("Nether" in titles(context)) { "Vorschlag fehlt: ${titles(context)}" }
    }

    /** Zweite Zeile, die erste ist die aktuelle Welt. */
    private fun chooseNether(context: ClientGameTestContext) {
        @Suppress("UNCHECKED_CAST")
        val worlds = context.setting<EntryView<*>>() as EntryView<Any>
        context.click(context.onSettings { checkNotNull(worlds.getEntryArea(worlds.entries[1])) })
    }

    private fun deleteWorld(context: ClientGameTestContext) {
        open(context, Category.WORLDS)
        chooseNether(context)
        val before = tracked.size
        context.ask()
        check(tracked.size == before) { "Ohne Rückfrage gelöscht" }
        context.takeScreenshot("settings-worlds-confirm")
        context.dismiss()
        check(tracked.size == before) { "Trotz Abbruch gelöscht" }
        context.confirm()
        check(tracked.size < before && tracked.any { it.kind == StorageKind.ENDER_CHEST }) { "Falsch gelöscht: ${tracked.map { it.name }}" }
        check(context.setting<EntryView<*>>().entries.size == 1) { "Die Welt steht noch da" }
        back(context)
        context.book { check(it.stock.size == tracked.size && "Nether" !in it.containers.titles) { "Das Buch zeigt noch ${it.containers.titles}" } }
    }

    private fun deleteAll(context: ClientGameTestContext) {
        // Auch Sicherungen anderer Testwelten liegen hier. Verschwinden darf nur die eigene.
        fun backups() = Files.list(folder).use { files -> files.map { it.name }.filter { it.endsWith(".bak") }.toList().toSet() }
        context.onClient { Session.flush() }
        val before = backups()
        open(context, Category.DATA)
        context.ask()
        check(tracked.isNotEmpty()) { "Ohne Rückfrage gelöscht" }
        context.takeScreenshot("settings-data-confirm")
        context.dismiss()
        context.confirm()
        check(tracked.isEmpty()) { "Nicht gelöscht" }
        saved(context) { state ->
            check(state.containers.isEmpty() && state.worlds.single().name == null) { "$state" }
            val gone = before - backups()
            check(gone.size == 1 && gone.single().startsWith("singleplayer_")) { "Vorher $before, verschwunden: $gone" }
        }
        back(context)
        context.openTab(Tab.SEARCH)
        context.book { check(it.isEmpty && it.results.isEmpty() && it.selected == null) { "Suche zeigt noch ${it.results.size}" } }
        context.closeScreen()
    }

    /** Der Stand auf der Festplatte. */
    private fun saved(context: ClientGameTestContext, action: (StashState) -> Unit) = context.onClient {
        Session.flush()
        val (state, problem) = StashStore(folder).load(Session.stash!!.state.server)
        check(problem == null) { "Nicht lesbar: $problem" }
        action(state)
    }

    private companion object {
        val FAR = BlockPoint(20_000, FLOOR, 20_000)
    }
}
