package me.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.bookbinder.api.BookbinderScreen
import me.tinyoverflow.bookbinder.api.widget.SortOrder
import me.tinyoverflow.bookbinder.internal.BookHeight
import me.tinyoverflow.bookbinder.internal.Config
import me.tinyoverflow.stashbook.client.SearchField
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.client.book.BookScreen
import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.WorldKey
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.KeyMapping

/** Bedient das Buch mit Maus und Tastatur und legt Screenshots zum Vergleich mit den Mockups ab. */
class BookGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        // Sonst passt auf die höheren Seiten alles, was hier zu viel sein soll.
        context.onClient { Config.get().setBookHeight(BookHeight.COMPACT) }
        context.useGerman()
        context.worldBuilder().create().use {
            context.window(1680, 944, 4)
            opensWithRebindableKey(context)
            grid(context)
            search(context)
            ordering(context)
            nothingFound(context)
            longNamesAndScrolling(context)
            contents(context)
            selectingText(context)
            typingAndClosing(context)
            smallWindow(context)
            context.window(1680, 944, 4)
        }
    }

    private fun opensWithRebindableKey(context: ClientGameTestContext) {
        val key = StashbookClient.openKey
        context.onClient { check(key in it.options.keyMappings) { "Taste fehlt in den Steuerungsoptionen" } }
        context.input.pressKey(InputConstants.KEY_B)
        context.waitForScreen(BookScreen::class.java)
        context.closeScreen()

        context.bind(key, InputConstants.KEY_K)
        context.input.pressKey(InputConstants.KEY_B)
        context.waitTicks(3)
        context.onClient { check(it.gui.screen() == null) { "Alte Taste öffnet das Buch noch" } }
        context.input.pressKey(InputConstants.KEY_K)
        context.waitForScreen(BookScreen::class.java)
        context.closeScreen()
        context.bind(key, InputConstants.KEY_B)
    }

    private fun grid(context: ClientGameTestContext) {
        context.openBook()
        context.takeScreenshot("book-grid")
        context.point(60.0, 70.0)
        context.takeScreenshot("book-grid-tooltip")
    }

    private fun search(context: ClientGameTestContext) {
        context.openBook()
        context.input.typeChars("quarz")
        context.waitTick()
        context.book { book ->
            check(book.results.size == 5) { "5 Treffer erwartet: ${book.results}" }
            check(book.results.map { it.count } == listOf(1472L, 640L, 192L, 96L, 41L)) { "Mengen: ${book.results}" }
            check(book.selected?.id == "minecraft:quartz") { "Auswahl: ${book.selected}" }
            val nearest = book.groups.first().hits.first()
            val shown = book.nearest.first()
            check(shown.startsWith("${nearest.distance} Bl") && shown.endsWith(nearest.container.name!!)) { "Fundort: $shown" }
        }
        context.takeScreenshot("book-search-quarz")
        context.point(60.0, 70.0)
        context.takeScreenshot("book-search-tooltip")
    }

    private fun ordering(context: ClientGameTestContext) {
        fun order(field: SearchField, descending: Boolean) = context.book { it.order(SortOrder(field.ordinal, descending)) }
        context.openBook()
        context.input.typeChars("quarz")
        context.waitTick()
        order(SearchField.NAME, false)
        val names = context.computeOnClient<List<String>, RuntimeException> { client -> (client.gui.screen() as BookScreen).run { results.map { nameOf(it.item) } } }
        check(names.size == 5 && names == names.sortedWith(java.text.Collator.getInstance(java.util.Locale.GERMAN))) { "Nach Name: $names" }
        order(SearchField.AMOUNT, false)
        context.book { book -> check(book.results.first().count == 41L) { "Kleinste Menge zuerst: ${book.results}" } }
        order(SearchField.DISTANCE, false)
        context.waitTicks(3)
        context.book { book ->
            val distances = book.nearest.map { it.substringBefore(" Bl").toIntOrNull() ?: Int.MAX_VALUE }
            check(distances == distances.sorted()) { "Nach Entfernung: ${book.nearest}" }
        }
        context.click(178.0, 40.0)
        context.waitTicks(12)
        context.takeScreenshot("book-search-order")
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        order(SearchField.AMOUNT, true)
    }

    private fun nothingFound(context: ClientGameTestContext) {
        context.openBook()
        context.input.typeChars("xyz")
        context.waitTick()
        context.book { book ->
            check(book.results.isEmpty() && book.selected == null && book.groups.isEmpty()) { "Treffer für xyz" }
            check(book.opened == null && book.rightPage == null) { "Rechts steht etwas ohne Auswahl" }
        }
        context.takeScreenshot("book-empty")
    }

    private fun longNamesAndScrolling(context: ClientGameTestContext) {
        context.openBook()
        context.input.typeChars("kupfer")
        context.waitTick()
        context.book { check(it.results.size >= 19) { "Nur ${it.results.size} Kupfer-Items" } }
        context.point(290.0, 74.0)
        context.takeScreenshot("book-long-names")

        context.point(100.0, 100.0)
        context.input.scroll(-2.0)
        context.waitTicks(10)
        val left = context.computeOnClient<Int, RuntimeException> { client ->
            val book = client.gui.screen() as BookScreen
            check(book.leftScroll.offset > 0 && book.rightScroll.offset == 0) { "links: ${book.leftScroll.offset}/${book.rightScroll.offset}" }
            book.leftScroll.offset
        }
        context.point(290.0, 100.0)
        context.input.scroll(-1.0)
        context.waitTicks(10)
        context.book { check(it.leftScroll.offset == left && it.rightScroll.offset > 0) { "rechts: ${it.leftScroll.offset}/${it.rightScroll.offset}" } }
        context.takeScreenshot("book-scrolled")
    }

    private fun contents(context: ClientGameTestContext) {
        context.openBook()
        context.input.typeChars("quarz")
        context.waitTick()
        context.clickRight("contents")
        context.book { check(it.opened?.name == "Quarzlager") { "Geöffnet: ${it.opened?.name}" } }
        context.input.setCursorPos(1.0, 1.0)
        context.takeScreenshot("book-contents")
        context.clickRight("back")
        context.book { check(it.opened == null) { "Zurück wirkt nicht" } }
    }

    /** Ziehen mit der Maus wählt Text aus, auch wenn sie das Feld dabei verlässt. */
    private fun selectingText(context: ClientGameTestContext) {
        context.openBook()
        context.input.typeChars("kupfer")
        context.point(160.0, 40.0)
        context.input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT)
        context.waitTick()
        context.point(20.0, 70.0)
        context.input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT)
        context.point(180.0, 70.0)
        context.input.typeChars("quarz")
        context.waitTick()
        context.book { check(it.query == "quarz") { "Suchtext nach dem Auswählen: ${it.query}" } }
    }

    private fun typingAndClosing(context: ClientGameTestContext) {
        context.openBook()
        context.input.pressKey(InputConstants.KEY_E)
        context.input.typeChars("e")
        context.waitTick()
        context.book { check(it.query == "e") { "Suchtext: ${it.query}" } }
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        context.waitTick()
        context.book { check(it.query.isEmpty()) { "Esc leert das Suchfeld nicht: ${it.query}" } }
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        context.waitTicks(2)
        context.onClient { check(it.gui.screen() == null) { "Esc schließt das Buch nicht" } }
    }

    private fun smallWindow(context: ClientGameTestContext) {
        context.window(640, 480, 2)
        context.openBook()
        context.input.typeChars("quarz")
        context.waitTick()
        context.takeScreenshot("book-small")
        context.click(100.0, 52.0 + 35 + 17)
        context.book { check(it.selected == it.results[1].item) { "Klick trifft ${it.selected}" } }
    }
}

internal fun ClientGameTestContext.onClient(action: (net.minecraft.client.Minecraft) -> Unit) =
    runOnClient<RuntimeException> { action(it) }

internal fun ClientGameTestContext.book(action: (BookScreen) -> Unit) = onClient { action(it.gui.screen() as BookScreen) }

internal fun ClientGameTestContext.closeScreen() {
    setScreen { null }
    waitTick()
}

internal fun ClientGameTestContext.openBook() {
    setScreen {
        val world = WorldKey("test", "minecraft:overworld", 1)
        val player = BlockPoint(100, 64, -300)
        BookScreen(DemoStock.stash(world, player), world, player)
    }
    waitTick()
    // Maus aus dem Bild, sonst verdecken Tooltips die Screenshots.
    input.setCursorPos(1.0, 1.0)
}

/** Zeigt auf einen Punkt in Buchkoordinaten. */
internal fun ClientGameTestContext.point(x: Double, y: Double) {
    val (px, py) = computeOnClient<Pair<Double, Double>, RuntimeException> { client ->
        val (gx, gy) = (client.gui.screen() as BookbinderScreen).run { screenX(x) to screenY(y) }
        gx * client.window.guiScale to gy * client.window.guiScale
    }
    input.setCursorPos(px, py)
    waitTick()
}

internal fun ClientGameTestContext.click(x: Double, y: Double) {
    point(x, y)
    input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT)
    waitTick()
}

internal fun ClientGameTestContext.window(width: Int, height: Int, guiScale: Int) {
    input.resizeWindow(width, height)
    onClient {
        it.options.guiScale().set(guiScale)
        it.resizeGui()
    }
    waitTick()
}

internal fun ClientGameTestContext.useGerman() {
    val reload = computeOnClient<java.util.concurrent.CompletableFuture<Void>, RuntimeException> {
        it.options.languageCode = "de_de"
        it.languageManager.setSelected("de_de")
        it.reloadResourcePacks()
    }
    waitFor({ reload.isDone }, 1200)
    waitFor({ it.gui.overlay() == null }, 1200)
}

internal fun ClientGameTestContext.bind(key: KeyMapping, code: Int) = onClient {
    key.setKey(InputConstants.Type.KEYBOARD.getOrCreate(code))
    KeyMapping.resetMapping()
}
