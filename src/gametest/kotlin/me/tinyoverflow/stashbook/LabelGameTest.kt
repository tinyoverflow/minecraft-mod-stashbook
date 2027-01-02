package me.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.stashbook.client.ContainerWatch
import me.tinyoverflow.stashbook.client.ItemGroups
import me.tinyoverflow.stashbook.client.LabelNote
import me.tinyoverflow.stashbook.client.LabelButton
import me.tinyoverflow.stashbook.client.Session
import me.tinyoverflow.stashbook.client.Settings
import me.tinyoverflow.stashbook.client.SortView
import me.tinyoverflow.stashbook.client.Sorting
import me.tinyoverflow.stashbook.client.SortingSlots
import me.tinyoverflow.stashbook.client.StashNbt
import me.tinyoverflow.stashbook.client.WorldProbe
import me.tinyoverflow.stashbook.client.book.BookScreen
import me.tinyoverflow.stashbook.client.book.BookScreen.Tab
import me.tinyoverflow.stashbook.client.book.Labels
import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.Label
import me.tinyoverflow.stashbook.core.SortTarget
import me.tinyoverflow.stashbook.mixin.ContainerFrameAccessor
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.registries.BuiltInRegistries
import java.nio.file.Path

/** Das Etikett an echten Kisten: beschriften, danach einsortieren, wieder abnehmen. */
class LabelGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        val pack = System.getenv("STASHBOOK_TEST_SHADERS")?.let { Shaders.install(Path.of(it)).first { zip -> "Complementary" in "$zip" }.fileName.toString() }
        context.worldBuilder().create().use { game ->
            context.platform(game)
            context.window(2560, 1440, 5)
            pack?.let { name -> context.onClient { Shaders.use(name) } }
            game.server.runCommand("gamemode survival @a")
            context.place(game, -2, 0, "minecraft:barrel{Items:[{Slot:0b,id:\"minecraft:white_wool\",count:64},{Slot:1b,id:\"minecraft:white_wool\",count:64}]}")
            context.place(game, 2, 0, "minecraft:chest[facing=west]")
            context.openAt(-2, 0)
            context.onClient { ContainerWatch.toggle(checkNotNull(ContainerWatch.active)) }
            context.closeContainer()
            listOf("white_wool 5", "oak_stairs 9", "spruce_stairs 3", "red_wool 2", "enchanted_book[stored_enchantments={sharpness:5}]", "trapped_chest 4").forEachIndexed { slot, item ->
                game.server.runCommand("item replace entity @p hotbar.$slot with minecraft:$item")
            }
            context.waitTicks(20)

            everyItemHasAGroup(context)
            label(context)
            sorts(context)
            inventory(context)
            book(context)
            small(context)
            remove(context)
            context.onClient { Settings.showLabels = false }
            context.openAt(2, 0)
            context.onClient { check(Screens.getWidgets(it.gui.screen()!!).none { widget -> widget is LabelButton }) { "Ausgeblendet, aber noch da" } }
            context.closeContainer()
            context.onClient {
                Settings.showLabels = true
                if (pack != null) Shaders.use(null)
            }
        }
    }

    private val labels: LabelNote get() = checkNotNull(ContainerWatch.active) { "Keine Kiste offen" }.labelNote
    private val options get() = checkNotNull(labels.menu) { "Kein Menü offen" }.options
    private val chest get() = tracked.single { container -> container.places.any { it.pos.x == 2 } }

    private fun click(context: ClientGameTestContext, find: () -> Area) {
        point(context, find)
        context.waitTick()
        context.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT)
        context.waitTick()
        context.input.setCursorPos(1.0, 1.0)
        context.waitTick()
    }

    private fun point(context: ClientGameTestContext, find: () -> Area) {
        val (x, y) = context.computeOnClient<Pair<Double, Double>, RuntimeException> {
            val area = find()
            area.centerX * it.window.guiScale to area.centerY * it.window.guiScale
        }
        context.input.setCursorPos(x, y)
    }

    /** Die Maus auf einem Lesezeichen, bis der Zettel ganz draußen ist. */
    private fun openPage(context: ClientGameTestContext, tab: Int) {
        point(context) { labels.tabs[tab] }
        context.waitTicks(10)
        context.onClient { check(labels.isOpen) { "Der Zettel bleibt stecken" } }
    }

    private fun clickButton(context: ClientGameTestContext) = click(context) {
        val button = Screens.getWidgets(ContainerWatch.active!!.screen).filterIsInstance<LabelButton>().single()
        Area(button.x, button.y, button.width, button.height)
    }

    /** Ein Platz der Schnellleiste. */
    private fun clickHotbar(context: ClientGameTestContext, index: Int) = click(context) {
        val screen = ContainerWatch.active!!.screen as AbstractContainerScreen<*>
        val frame = screen as ContainerFrameAccessor
        val slot = screen.menu.slots.takeLast(9)[index]
        Area(frame.leftPos + slot.x, frame.topPos + slot.y, 16, 16)
    }

    private fun choose(context: ClientGameTestContext, index: Int) = click(context) { labels.menu!!.spots[index] }

    /** Nur das Kreativmenü als Gruppe wäre zu grob. Ausgenommen ist, was es im Überleben nicht gibt oder keine Verwandten hat. */
    private fun everyItemHasAGroup(context: ClientGameTestContext) = context.onClient {
        val alone = setOf("air", "barrier", "bedrock", "light", "jigsaw", "debug_stick", "spawner", "creaking_heart")
        val missing = BuiltInRegistries.ITEM.keySet().filter { it.namespace == "minecraft" }.map { it.path }
            .filter { it !in alone && "command_block" !in it && "structure_" !in it && "test_" !in it }
            .filter { ItemGroups.of(ItemKey("minecraft:$it")).none { group -> !group.startsWith("tab/") } }
        check(missing.isEmpty()) { "Ohne Gruppe: $missing" }
        // So viel Platz lässt die Auswahl bei 1920 x 1080 neben der Kiste.
        val long = ItemGroups.ids.map { id -> ItemGroups.name(id).string }.filter { name -> it.font.width(name) > 150 }
        check(long.isEmpty()) { "Zu lang: $long" }
    }

    private fun label(context: ClientGameTestContext) {
        context.openAt(2, 0)
        clickButton(context)
        context.onClient { check(labels.assigning && labels.tabs.isEmpty() && tracked.size == 1) { "Das Namensschild allein erfasst noch nichts" } }
        context.takeScreenshot("label-empty")
        clickHotbar(context, 0)
        context.onClient {
            check(it.player!!.containerMenu.carried.isEmpty) { "Der Klick bewegt das Item" }
            check(options == listOf(Label.Single(ItemKey("minecraft:white_wool")), Label.Group("wool"))) { "Auswahl: $options" }
        }
        choose(context, 0)
        context.onClient { check(chest.labels == listOf(Label.Single(ItemKey("minecraft:white_wool")))) { "Etikett: ${chest.labels}" } }
        clickHotbar(context, 1)
        context.onClient { check(options.drop(1).take(2) == listOf(Label.Group("wooden_stairs"), Label.Group("stairs"))) { "Auswahl: $options" } }
        context.takeScreenshot("label-choice-stairs")
        choose(context, 1)
        clickHotbar(context, 4)
        choose(context, 0)
        clickHotbar(context, 5)
        context.onClient { check(options.drop(1).take(2) == listOf(Label.Group("chests"), Label.Group("containers"))) { "Auswahl: $options" } }
        point(context) { labels.menu!!.spots[1] }
        context.waitTicks(3)
        context.takeScreenshot("label-choice-chest")
        // Der Klick auf ein vergebenes Etikett nimmt es wieder ab.
        choose(context, 1)
        context.onClient { check(Label.Group("chests") in chest.labels) { "Etikett: ${chest.labels}" } }
        clickHotbar(context, 5)
        context.takeScreenshot("label-choice-assigned")
        choose(context, 1)
        context.onClient { check(Label.Group("chests") !in chest.labels) { "Etikett: ${chest.labels}" } }

        clickHotbar(context, 5)
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        context.waitTick()
        context.onClient { check(labels.menu == null && labels.assigning) { "Escape schließt mehr als das Menü" } }
        context.onClient { client ->
            val saved = StashNbt.read(StashNbt.write(Session.stash!!.state)).containers.single { it.id == chest.id }.labels
            check(saved == chest.labels) { "Gespeichert: $saved" }
            val names = saved.map(Labels(client, emptyList()) { null }::label)
            check(names == listOf("Nur Weiße Wolle", "Holztreppen", "Nur Verzaubertes Buch: Schärfe V")) { "Namen: $names" }
        }
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        context.waitTick()
        context.onClient { check(!labels.assigning && it.gui.screen() is AbstractContainerScreen<*>) { "Escape schließt mehr als das Zuordnen" } }
        clickHotbar(context, 3)
        context.onClient { check(it.player!!.containerMenu.carried.count == 2) { "Danach bewegen Klicks wieder Items" } }
        clickHotbar(context, 3)
        pages(context)
        context.closeContainer()
        context.onClient { check(chest.labels.size == 3) { "Schließen nimmt Etiketten ab" } }
    }

    /** Die einzelnen Items teilen sich die erste Seite, danach kommt jede Gruppe. */
    private fun pages(context: ClientGameTestContext) {
        context.waitTicks(10)
        context.onClient { check(labels.tabs.size == 2 && !labels.isOpen) { "Lesezeichen: ${labels.tabs}" } }
        context.takeScreenshot("label-tabs")
        openPage(context, 0)
        context.takeScreenshot("label-page-singles")
        openPage(context, 1)
        context.onClient { check(labels.removers.size == 1) { "Eine Gruppe hat nur ein Kreuz" } }
        context.takeScreenshot("label-page-group")
        context.input.setCursorPos(1.0, 1.0)
        context.waitTicks(15)
        context.onClient { check(!labels.isOpen) { "Der Zettel bleibt draußen" } }

        val before = context.computeOnClient<List<Label>, RuntimeException> { chest.labels }
        val many = listOf("wool", "redstone", "chests", "beds", "candles", "planks", "logs", "swords", "doors").filter { it in ItemGroups.ids }
        fun put(labels: List<Label>) = context.onClient { Session.stash!!.label(chest.id, labels); Session.changed(Session.stash!!) }
        context.onClient { check(many.size >= 6) { "Zu wenige Gruppen zum Testen: $many aus ${ItemGroups.ids}" } }
        put(before + ItemGroups.ids.filter { it.startsWith("tab/redstone") || "redstone" in it }.take(1).map(Label::Group) + many.map(Label::Group))
        context.waitTicks(3)
        context.onClient { check(labels.tabs.size == 6) { "Neben eine Kiste passen sechs: ${labels.tabs.size}" } }
        context.takeScreenshot("label-many")
        openPage(context, 2)
        fun without() = chest.labels.filterIsInstance<Label.Group>()[1].without
        click(context) { labels.members[2] }
        click(context) { labels.members[8] }
        context.onClient { check(without().size == 2) { "Ausgeschlossen: ${without()}" } }
        context.takeScreenshot("label-excluded")
        click(context) { labels.members[8] }
        context.onClient { check(without().size == 1 && labels.members.size > 8) { "Ausgeschlossene bleiben sichtbar: ${without()}" } }
        openPage(context, 2)
        // Das Lesezeichen ist schon draußen, die Maus liegt also noch nicht auf der Seite.
        point(context) { labels.members[7] }
        context.waitTicks(3)
        val top = context.computeOnClient<Area, RuntimeException> { labels.members[0] }
        // Erst bewegt das Rad die Seite, dann auf einem Lesezeichen die Leiste.
        context.input.scroll(-2.5)
        context.waitTicks(10)
        context.onClient { check(labels.members[0] != top) { "Das Mausrad bewegt die Seite nicht" } }
        context.takeScreenshot("label-page-long")
        point(context) { labels.tabs[5] }
        context.waitTick()
        repeat(3) { context.input.scroll(-1.0); context.waitTick() }
        context.waitTicks(5)
        context.takeScreenshot("label-many-scrolled")
        context.onClient { check(labels.firstTab == 3) { "Das Mausrad bewegt die Lesezeichen nicht: ${labels.firstTab}" } }
        context.input.setCursorPos(1.0, 1.0)
        put(before)
        context.waitTicks(15)
    }

    private fun select(context: ClientGameTestContext, slot: Int) {
        context.onClient { it.player!!.inventory.selectedSlot = slot }
        context.waitTicks(3)
    }

    /** Die leere Kiste gewinnt gegen das Fass voller Wolle. */
    private fun sorts(context: ClientGameTestContext) {
        context.input.pressKey(Sorting.key)
        for ((slot, right) in listOf(0 to true, 1 to true, 2 to true, 4 to true, 3 to false)) {
            select(context, slot)
            context.onClient { check((Sorting.target as? SortTarget.Near)?.hit?.container?.id == if (right) chest.id else null) { "Platz $slot: ${Sorting.target}" } }
        }
        select(context, 2)
        context.onClient { it.player!!.yRot = -90f; it.player!!.xRot = 20f }
        context.waitTicks(20)
        context.takeScreenshot("label-sorting")
    }

    private fun inventory(context: ClientGameTestContext) {
        context.onClient { Settings.sortView = SortView.INVENTORY; Sorting.stockChanged() }
        context.openAt(2, 0)
        context.waitTicks(3)
        context.onClient { check(SortingSlots.marks.keys == setOf(0, 1, 2, 4)) { "Hervorgehoben: ${SortingSlots.marks}" } }
        context.takeScreenshot("label-slots")
        context.closeContainer()
        context.onClient { Settings.sortView = SortView.BEST; Sorting.stop() }
    }

    private fun book(context: ClientGameTestContext) {
        context.setScreen { BookScreen(Session.stash!!, WorldProbe.current!!, BlockPoint(0, FLOOR, 0)) }
        context.waitTick()
        context.openTab(Tab.CONTAINERS)
        context.book { book -> if (book.opened?.id != chest.id) check(book.containers.groups.first().hits[1].container.id == chest.id) }
        context.clickLeftEntry("containers") { screen -> screen.containers.containers.first { it.hit.container.id == chest.id } }
        context.input.setCursorPos(1.0, 1.0)
        context.waitTick()
        context.book { check(it.containers.contents.labelled) { "Das Buch zeigt kein Etikett" } }
        context.takeScreenshot("label-book")
        context.closeScreen()
    }

    private fun small(context: ClientGameTestContext) {
        context.openAt(2, 0)
        clickButton(context)
        context.window(640, 480, 2)
        context.onClient { check(labels.assigning) { "Die neue Größe beendet das Zuordnen" } }
        clickHotbar(context, 5)
        context.takeScreenshot("label-small-choice")
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        openPage(context, 1)
        context.takeScreenshot("label-small")
        context.input.setCursorPos(1.0, 1.0)
        context.window(2560, 1440, 5)
    }

    private fun remove(context: ClientGameTestContext) {
        openPage(context, 1)
        click(context) { labels.removers.single() }
        context.onClient { check(chest.labels.size == 2 && chest.labels.none { it is Label.Group }) { "Nach dem Kreuz: ${chest.labels}" } }
        // Das Kreuz auf einem einzelnen Item erscheint erst unter der Maus und nimmt nur dieses ab.
        openPage(context, 0)
        val first = context.computeOnClient<Area, RuntimeException> { labels.tabs[0].let { Area(it.x - 98, it.y + 23, 14, 14) } }
        point(context) { first }
        context.waitTicks(3)
        context.takeScreenshot("label-single-hover")
        click(context) { labels.removers.single() }
        context.onClient { check(chest.labels.size == 1) { "Nach dem kleinen Kreuz: ${chest.labels}" } }
        context.closeContainer()
    }
}
