package me.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.stashbook.api.Stashbook
import me.tinyoverflow.stashbook.client.ContainerWatch
import me.tinyoverflow.stashbook.client.Marker
import me.tinyoverflow.stashbook.client.Session
import me.tinyoverflow.stashbook.client.Settings
import me.tinyoverflow.stashbook.client.WorldProbe
import me.tinyoverflow.stashbook.client.book.BookScreen
import me.tinyoverflow.stashbook.client.book.BookScreen.Tab
import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.StorageKind
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.minecraft.world.item.Items
import net.minecraft.world.phys.AABB

/** Markieren aus dem Buch und wann die Markierung endet. */
class MarkerGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.worldBuilder().create().use { game ->
            context.platform(game)
            context.window(1680, 944, 4)
            val item = "{Items:[{Slot:0b,id:\"minecraft:stone\",count:5}]}"
            context.place(game, 0, 4, "minecraft:chest[facing=north,type=left]$item")
            context.place(game, 1, 4, "minecraft:chest[facing=north,type=right]")
            context.place(game, -2, 0, "minecraft:barrel$item")
            context.place(game, 2, 0, "minecraft:ender_chest")
            for ((x, z) in listOf(0 to 4, -2 to 0, 2 to 0)) track(context, x, z)

            doubleClick(context)
            wrongDoubleClick(context)
            flags(context)
            fromOtherMods(context)
            buttons(context)
            visible(context, game)
            endsWhenOpened(context)
            enderChest(context)
            otherWorld(context)
            endsWhenGone(context)
        }
        context.onClient { check(Marker.marked.isEmpty()) { "Nach dem Verlassen noch markiert" } }
    }

    private fun track(context: ClientGameTestContext, x: Int, z: Int) {
        context.openAt(x, z)
        context.onClient { ContainerWatch.toggle(checkNotNull(ContainerWatch.active)) }
        context.closeContainer()
    }

    private fun id(kind: StorageKind) = tracked.single { it.kind == kind }.id

    /** Das echte Buch. Reihenfolge der Behälter nach Entfernung: Fass, Endertruhe, große Truhe. */
    private fun open(context: ClientGameTestContext, tab: Tab) {
        context.setScreen { BookScreen(Session.stash!!, WorldProbe.current!!, BlockPoint(-1, FLOOR, 0), Session) }
        context.waitTick()
        context.openTab(tab)
    }

    private fun press(context: ClientGameTestContext, vararg rows: Pair<Double, Double>) {
        for ((x, y) in rows) {
            context.point(x, y)
            context.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT)
        }
        context.waitTick()
    }

    private fun row(context: ClientGameTestContext, index: Int): Pair<Double, Double> =
        context.entryArea({ it.leftPage }, "containers") { it.containers.containers[index] }.let { it.centerX to it.centerY }

    private fun doubleClick(context: ClientGameTestContext) {
        open(context, Tab.CONTAINERS)
        press(context, row(context, 0), row(context, 0))
        context.onClient {
            check(Marker.marked == setOf(id(StorageKind.BARREL))) { "Markiert: ${Marker.marked}" }
            check(it.gui.screen() == null) { "Buch bleibt offen" }
        }
        open(context, Tab.CONTAINERS)
        press(context, row(context, 0), row(context, 0))
        context.onClient {
            check(Marker.marked.isEmpty()) { "Zweites Mal hebt nicht auf" }
            check(it.gui.screen() is BookScreen) { "Buch schließt beim Aufheben" }
        }
        // Auch auf der Suchseite rechts: beide Behälter mit Stein.
        open(context, Tab.SEARCH)
        val found = context.entryArea({ it.rightPage }, "containers") { it.locations[0] }.let { it.centerX to it.centerY }
        press(context, found, found)
        context.onClient { check(Marker.marked == setOf(id(StorageKind.BARREL))) { "Suche markiert: ${Marker.marked}" } }
        context.onClient { Marker.clear() }
    }

    private fun wrongDoubleClick(context: ClientGameTestContext) {
        open(context, Tab.CONTAINERS)
        press(context, row(context, 1), row(context, 0))
        context.book {
            check(Marker.marked.isEmpty()) { "Klick auf zwei Zeilen markiert" }
            check(it.opened?.id == id(StorageKind.BARREL)) { "Nicht ausgewählt: ${it.opened}" }
        }
    }

    /** Das Fähnchen rechts in der Zeile markiert, ohne das Buch zu schließen. */
    private fun flags(context: ClientGameTestContext) {
        open(context, Tab.CONTAINERS)
        fun flag(index: Int) = context.entryArea({ it.leftPage }, "containers") { it.containers.containers[index] }.let { it.x + it.w - 6.0 to it.y + 15.0 }
        press(context, flag(0))
        press(context, flag(2))
        context.book {
            check(Marker.marked == setOf(id(StorageKind.BARREL), id(StorageKind.LARGE_CHEST))) { "Mit Fähnchen markiert: ${Marker.marked}" }
        }
        val (x, y) = flag(1)
        context.point(x, y)
        context.takeScreenshot("marker-flags")
        press(context, flag(0))
        context.book { check(Marker.marked == setOf(id(StorageKind.LARGE_CHEST))) { "Fähnchen hebt nicht auf: ${Marker.marked}" } }
        context.closeScreen()
        context.input.pressKey(Marker.clearKey)
        context.waitTick()
        context.onClient { check(Marker.marked.isEmpty()) { "Die Taste entfernt nicht alles" } }
    }

    private fun fromOtherMods(context: ClientGameTestContext) = context.onClient {
        check(Stashbook.getCount(Items.STONE) == 10L && Stashbook.getCount(Items.DIRT) == 0L) { "Bestand: ${Stashbook.getCounts()}" }
        check(Stashbook.fetch(mapOf(Items.STONE to 5L)) == Stashbook.Fetched(1, mapOf())) { "Ein Behälter reicht nicht" }
        check(Marker.marked == setOf(id(StorageKind.BARREL))) { "Nicht der nächste" }
        check(Stashbook.fetch(mapOf(Items.STONE to 12L, Items.DIRT to 1L)) == Stashbook.Fetched(2, mapOf(Items.STONE to 2L, Items.DIRT to 1L))) { "Was fehlt, ist falsch" }
        check(Stashbook.getHighlighted() == 2) { "Markiert: ${Marker.marked}" }
        Stashbook.clearHighlights()
    }

    private fun buttons(context: ClientGameTestContext) {
        open(context, Tab.SEARCH)
        context.clickRight("mark")
        context.onClient {
            check(Marker.marked == setOf(id(StorageKind.BARREL)) && it.gui.screen() == null) { "Button der Suche" }
            val box = Marker.boxes(WorldProbe.current!!).single()
            check(box == AABB(-2.0, FLOOR + 0.0, 0.0, -1.0, FLOOR + 1.0, 1.0).inflate(0.02)) { "Umriss des Fasses: $box" }
        }
        open(context, Tab.CONTAINERS)
        press(context, row(context, 2))
        context.clickRight("mark")
        context.onClient {
            check(Marker.marked == setOf(id(StorageKind.BARREL), id(StorageKind.LARGE_CHEST))) { "Nicht beide markiert: ${Marker.marked}" }
            val box = Marker.boxes(WorldProbe.current!!).last()
            check(box == AABB(1 / 16.0, FLOOR + 0.0, 4 + 1 / 16.0, 2 - 1 / 16.0, FLOOR + 14 / 16.0, 5 - 1 / 16.0).inflate(0.02)) { "Umriss: $box" }
        }
        open(context, Tab.CONTAINERS)
        press(context, row(context, 2))
        context.input.setCursorPos(1.0, 1.0)
        context.takeScreenshot("marker-book")
        context.closeScreen()
    }

    private fun visible(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.onClient { it.player!!.yRot = 0f; it.player!!.xRot = 25f }
        context.waitTicks(3)
        context.takeScreenshot("marker-open")
        game.server.runCommand("fill -1 $FLOOR 2 2 ${FLOOR + 1} 2 minecraft:stone")
        context.waitTicks(5)
        checkOutline(context.takeScreenshot("marker-wall"), visible = true)
        context.onClient { Settings.markThroughWalls = false }
        context.waitTicks(3)
        checkOutline(context.takeScreenshot("marker-wall-off"), visible = false)
        context.onClient { Settings.markThroughWalls = true }
        game.server.runCommand("fill -1 $FLOOR 2 2 ${FLOOR + 1} 2 minecraft:air")
        context.waitTicks(5)
    }

    private fun endsWhenOpened(context: ClientGameTestContext) {
        context.openAt(-2, 0)
        context.closeContainer()
        context.onClient { check(Marker.marked == setOf(id(StorageKind.LARGE_CHEST))) { "Fremder Behälter beendet die Markierung" } }
        context.openAt(1, 4)
        context.onClient { check(Marker.marked.isEmpty()) { "Öffnen beendet die Markierung nicht" } }
        context.closeContainer()
    }

    private fun enderChest(context: ClientGameTestContext) {
        open(context, Tab.CONTAINERS)
        press(context, row(context, 1), row(context, 1))
        context.onClient { check(Marker.marked == setOf(id(StorageKind.ENDER_CHEST)) && Marker.boxes(WorldProbe.current!!).size == 1) { "Endertruhe" } }
        // Aus einer anderen Welt gesehen steht sie unter „Überall“ und hat keinen Ort.
        context.onClient { Marker.clear() }
        context.setScreen { BookScreen(Session.stash!!, WorldProbe.current!!.copy(dimension = "test:anders"), BlockPoint(0, FLOOR, 0), Session) }
        context.waitTick()
        context.openTab(Tab.CONTAINERS)
        press(context, row(context, 0), row(context, 0))
        context.book {
            check(it.opened?.kind == StorageKind.ENDER_CHEST) { "Oben steht ${it.opened}" }
            check(Marker.marked.isEmpty()) { "Endertruhe ohne Ort markiert" }
        }
        // Behälter einer anderen Welt lassen sich markieren, der Umriss gehört aber nur dorthin.
        press(context, row(context, 1), row(context, 1))
        context.onClient { check(Marker.marked.isNotEmpty() && it.gui.screen() == null) { "Andere Welt nicht markierbar" } }
    }

    private fun otherWorld(context: ClientGameTestContext) = context.onClient {
        val here = WorldProbe.current!!
        check(Marker.boxes(here).size == 1) { "Umriss fehlt in seiner Welt" }
        check(Marker.boxes(here.copy(dimension = "minecraft:the_nether")).isEmpty()) { "Umriss in der falschen Welt" }
    }

    private fun endsWhenGone(context: ClientGameTestContext) {
        context.onClient {
            val stash = Session.stash!!
            stash.untrack(Marker.marked.single())
            check(Marker.marked.isEmpty() && Marker.boxes(WorldProbe.current!!).isEmpty()) { "Entfernter Behälter noch markiert" }
        }
        open(context, Tab.CONTAINERS)
        press(context, row(context, 0), row(context, 0))
        context.onClient {
            check(Marker.marked.isNotEmpty()) { "Für den letzten Fall nichts markiert" }
        }
    }
}
