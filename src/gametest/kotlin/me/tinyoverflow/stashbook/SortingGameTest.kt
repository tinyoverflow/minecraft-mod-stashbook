package me.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.stashbook.client.ContainerWatch
import me.tinyoverflow.stashbook.client.Marker
import me.tinyoverflow.stashbook.client.Notices
import me.tinyoverflow.stashbook.client.Session
import me.tinyoverflow.stashbook.client.Settings
import me.tinyoverflow.stashbook.client.SortView
import me.tinyoverflow.stashbook.client.Sorting
import me.tinyoverflow.stashbook.client.SortingSlots
import me.tinyoverflow.stashbook.client.WorldProbe
import me.tinyoverflow.stashbook.core.SortTarget
import me.tinyoverflow.stashbook.mixin.ContainerFrameAccessor
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen

/** Der Einsortier-Modus: folgt der Hand, dem Zeigen im Inventar und dem Füllstand. */
class SortingGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.worldBuilder().create().use { game ->
            context.platform(game)
            context.window(1680, 944, 4)
            game.server.runCommand("gamemode survival @a")
            // Links ein Rest Stein, dahinter das Steinlager, rechts Erde, eine Endertruhe bleibt leer.
            context.place(game, -2, 0, "minecraft:barrel{Items:[{Slot:0b,id:\"minecraft:stone\",count:2}]}")
            context.place(game, 0, 4, "minecraft:chest[facing=north,type=left]{Items:[${stacks("stone", 26)},{Slot:26b,id:\"minecraft:stone\",count:60}]}")
            context.place(game, 1, 4, "minecraft:chest[facing=north,type=right]{Items:[${stacks("stone", 26)},{Slot:26b,id:\"minecraft:stone\",count:64}]}")
            context.place(game, 2, 0, "minecraft:barrel{Items:[{Slot:0b,id:\"minecraft:dirt\",count:5}]}")
            for ((x, z) in listOf(-2 to 0, 0 to 4, 2 to 0)) {
                context.openAt(x, z)
                context.onClient { ContainerWatch.toggle(checkNotNull(ContainerWatch.active)) }
                context.closeContainer()
            }
            give(game, 0, "stone 4")
            give(game, 1, "dirt 3")
            give(game, 2, "apple 1")
            game.server.runCommand("item replace entity @p inventory.0 with minecraft:dirt 8")
            context.waitTicks(5)

            followsHand(context)
            appearance(context, game)
            allGraded(context, game)
            nextWhenFull(context, game)
            pointing(context)
            range(context)
            wholeInventory(context, game)
            ends(context)
            press(context)
            select(context, 1)
        }
        context.onClient { check(!Sorting.active && Sorting.target == null) { "Nach dem Verlassen noch an" } }
    }

    private fun stacks(item: String, count: Int) = (0 until count).joinToString(",") { "{Slot:${it}b,id:\"minecraft:$item\",count:64}" }
    private fun give(game: TestSingleplayerContext, slot: Int, item: String) = game.server.runCommand("item replace entity @p hotbar.$slot with minecraft:$item")
    private fun id(x: Int, z: Int) = tracked.single { container -> container.places.any { it.pos.x == x && it.pos.z == z } }.id
    private fun press(context: ClientGameTestContext) {
        context.input.pressKey(Sorting.key)
        context.waitTicks(2)
    }

    private fun select(context: ClientGameTestContext, slot: Int) {
        context.onClient { it.player!!.inventory.selectedSlot = slot }
        context.waitTicks(3)
    }

    private fun near(): String? = (Sorting.target as? SortTarget.Near)?.hit?.container?.id

    private fun expect(context: ClientGameTestContext, id: String?, what: String) = context.onClient {
        check(near() == id) { "$what: ${Sorting.target}" }
        check(Sorting.outlines(WorldProbe.current!!).size == if (id == null) 0 else 1) { "$what: Umriss" }
    }

    private fun followsHand(context: ClientGameTestContext) {
        select(context, 0)
        expect(context, null, "Vor dem Einschalten")
        press(context)
        context.expectToast(Notices.SORTING, "Einsortieren an: Beste Kiste für das Item in deiner Hand")
        context.takeScreenshot("sorting-toast")
        expect(context, id(0, 4), "Stein gehört ins Lager, nicht zum Rest")
        select(context, 1)
        expect(context, id(2, 0), "Erde")
        select(context, 2)
        expect(context, null, "Apfel")
        context.onClient { check(Sorting.target == SortTarget.None) { "Apfel: ${Sorting.target}" } }
        select(context, 5)
        context.onClient { check(Sorting.target == null && Sorting.active) { "Leere Hand: ${Sorting.target}" } }
        select(context, 0)
    }

    private fun appearance(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.onClient { it.player!!.yRot = 0f; it.player!!.xRot = 25f }
        select(context, 1)
        select(context, 0)
        context.takeScreenshot("sorting-open")
        game.server.runCommand("fill -1 $FLOOR 2 2 ${FLOOR + 1} 2 minecraft:stone")
        context.waitTicks(5)
        context.takeScreenshot("sorting-wall")
        game.server.runCommand("fill -1 $FLOOR 2 2 ${FLOOR + 1} 2 minecraft:air")
        context.waitTicks(3)
    }

    /** Lager blau wie die beste Kiste, Rest rot, ein halb so großes Lager dazwischen. Das volle Fass bleibt ohne Umriss. */
    private fun allGraded(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.place(game, -3, 4, "minecraft:barrel{Items:[${stacks("stone", 26)}]}")
        context.place(game, 3, 3, "minecraft:barrel{Items:[${stacks("stone", 27)}]}")
        for ((x, z) in listOf(-3 to 4, 3 to 3)) {
            context.openAt(x, z)
            context.onClient { ContainerWatch.toggle(checkNotNull(ContainerWatch.active)) }
            context.closeContainer()
        }
        context.onClient { Settings.sortView = SortView.ALL; Sorting.stockChanged() }
        select(context, 1)
        select(context, 0)
        context.onClient {
            val found = (Sorting.target as SortTarget.Many).hits.map { it.container.id }
            check(found == listOf(id(0, 4), id(-3, 4), id(-2, 0))) { "Alle Kisten: $found" }
            check(Sorting.outlines(WorldProbe.current!!).map { it.second.stroke() }.distinct().size == 3) { "Farben unterscheiden sich nicht" }
            check(Sorting.outlines(WorldProbe.current!!).first().second == Sorting.STYLE) { "Größte Menge hat nicht die Farbe der besten Kiste" }
            it.player!!.yRot = 45f; it.player!!.xRot = 30f
        }
        context.waitTicks(3)
        context.takeScreenshot("sorting-all")
        context.onClient { Settings.sortView = SortView.BEST; it.player!!.yRot = 0f }
        for ((x, z) in listOf(-3 to 4, 3 to 3)) {
            context.onClient { Session.stash!!.untrack(id(x, z)); Sorting.stockChanged() }
            context.place(game, x, z, "minecraft:air")
        }
        context.waitTicks(3)
        expect(context, id(0, 4), "Wieder nur die beste")
    }

    /** Die vier Steine füllen das Lager. Danach ist der Rest dran, dann ist auch er voll. */
    private fun nextWhenFull(context: ClientGameTestContext, game: TestSingleplayerContext) {
        val rest = id(-2, 0)
        context.openAt(0, 4)
        context.input.setCursorPos(1.0, 1.0)
        context.onClient { client ->
            val menu = (client.gui.screen() as AbstractContainerScreen<*>).menu
            val slot = menu.slots.indexOfFirst { it.container === client.player!!.inventory && it.containerSlot == 0 }
            client.gameMode!!.handleContainerInput(menu.containerId, slot, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, client.player!!)
        }
        context.waitTicks(3)
        context.closeContainer()
        context.onClient { check(Sorting.target == null) { "Hand ist leer: ${Sorting.target}" } }
        give(game, 0, "stone 9")
        context.waitTicks(5)
        expect(context, rest, "Lager voll")
        // Die Kiste aus dem Buch markiert: dann zeigt sie nur jene Farbe.
        context.onClient {
            val hit = (Sorting.target as SortTarget.Near).hit
            Marker.toggle(Session.stash!!, hit)
            check(Marker.outlines(WorldProbe.current!!).single().second === Marker.STYLE) { "Zwei Umrisse um dieselbe Kiste" }
            Marker.clear()
        }
        val fill = "data merge block -2 $FLOOR 0 {Items:[${stacks("stone", 27)}]}"
        game.server.runCommand(fill)
        context.openAt(-2, 0)
        context.closeContainer()
        context.waitTicks(3)
        context.onClient { check(Sorting.target == SortTarget.Full) { "Alles voll: ${Sorting.target}" } }
    }

    private fun pointing(context: ClientGameTestContext) {
        press(context)
        context.onClient { check(!Sorting.active) { "Zweiter Druck schaltet nicht aus" } }
        context.setScreen { InventoryScreen(net.minecraft.client.Minecraft.getInstance().player!!) }
        context.waitTicks(3)
        // Erste Zelle über der Hotbar.
        val (x, y) = context.computeOnClient<Pair<Double, Double>, RuntimeException> { client ->
            val screen = client.gui.screen() as AbstractContainerScreen<*>
            val frame = screen as ContainerFrameAccessor
            val slot = screen.menu.slots.first { it.container === client.player!!.inventory && it.containerSlot == 9 }
            val scale = client.window.guiScale.toDouble()
            (frame.leftPos + slot.x + 8) * scale to (frame.topPos + slot.y + 8) * scale
        }
        context.input.setCursorPos(x, y)
        context.waitTicks(3)
        press(context)
        context.takeScreenshot("sorting-inventory")
        context.closeContainer()
        context.waitTicks(2)
        expect(context, id(2, 0), "Im Inventar gezeigte Erde, in der Hand ist Stein")
        context.openAt(2, 0)
        context.closeContainer()
        context.waitTicks(2)
        context.onClient { check(Sorting.target == SortTarget.Full) { "Nach dem Öffnen gilt die Hand: ${Sorting.target}" } }
    }

    private fun range(context: ClientGameTestContext) {
        select(context, 1)
        expect(context, id(2, 0), "Erde in Reichweite")
        context.onClient { Settings.sortRange = 1; Sorting.stockChanged() }
        context.waitTicks(2)
        context.onClient { check(Sorting.target is SortTarget.Far) { "Außer Reichweite: ${Sorting.target}" } }
        // Ohne Anstoß: die Prüfung läuft von selbst.
        context.onClient { Settings.sortRange = Sorting.DEFAULT_RANGE }
        context.waitTicks(25)
        expect(context, id(2, 0), "Wieder in Reichweite")
    }

    /** Erde und ein Bündel mit Erde gehören in das Erdfass, ein Apfel nicht. Stein hat keinen Platz mehr. */
    private fun wholeInventory(context: ClientGameTestContext, game: TestSingleplayerContext) {
        game.server.runCommand("item replace entity @p inventory.1 with minecraft:bundle[bundle_contents=[{id:\"minecraft:dirt\",count:3}]]")
        game.server.runCommand("item replace entity @p inventory.2 with minecraft:shulker_box[container=[{slot:0,item:{id:\"minecraft:apple\",count:3}}]]")
        context.onClient { Settings.sortView = SortView.INVENTORY; Sorting.stockChanged() }
        context.waitTicks(5)
        context.onClient {
            check(Sorting.inventoryHits.map { hit -> hit.container.id } == listOf(id(2, 0))) { "Ganzes Inventar: ${Sorting.inventoryHits}" }
            check(Sorting.outlines(WorldProbe.current!!).size == 1) { "Umriss für das ganze Inventar" }
            check(SortingSlots.marks.isEmpty()) { "Ohne offene Kiste hervorgehoben" }
        }
        context.openAt(2, 0)
        context.waitTicks(3)
        context.input.setCursorPos(1.0, 1.0)
        context.onClient {
            val expected = mapOf(1 to SortingSlots.Mark.ITEM, 9 to SortingSlots.Mark.ITEM, 10 to SortingSlots.Mark.CONTENT)
            check(SortingSlots.marks == expected) { "Hervorgehoben: ${SortingSlots.marks}" }
        }
        context.takeScreenshot("sorting-slots")
        // Sobald das Fass voll ist, gehört nichts mehr hinein.
        game.server.runCommand("data merge block 2 $FLOOR 0 {Items:[${stacks("dirt", 27)}]}")
        context.waitTicks(5)
        context.onClient { check(SortingSlots.marks.isEmpty()) { "Volles Fass: ${SortingSlots.marks}" } }
        context.closeContainer()
        context.waitTicks(3)
        context.onClient { check(Sorting.inventoryHits.isEmpty()) { "Alles voll: ${Sorting.inventoryHits}" } }
        game.server.runCommand("data merge block 2 $FLOOR 0 {Items:[{Slot:0b,id:\"minecraft:dirt\",count:5}]}")
        context.openAt(2, 0)
        context.closeContainer()
        context.onClient { Settings.sortView = SortView.BEST; Sorting.stockChanged() }
        context.waitTicks(3)
        expect(context, id(2, 0), "Wieder für die Hand")
    }

    private fun ends(context: ClientGameTestContext) {
        context.onClient { Session.stash!!.untrack(id(2, 0)); check(Sorting.outlines(WorldProbe.current!!).isEmpty()) { "Entfernter Behälter umrandet" } }
        press(context)
        expect(context, null, "Ausgeschaltet")
        context.expectToast(Notices.SORTING, "Einsortieren aus: ")
        context.onClient { Settings.toastSorting = false }
        repeat(2) { press(context) }
        context.expectToast(Notices.SORTING, "Einsortieren aus: ")
        context.onClient { Settings.toastSorting = true }
    }
}
