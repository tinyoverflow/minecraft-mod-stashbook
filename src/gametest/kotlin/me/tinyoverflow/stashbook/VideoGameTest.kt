package me.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.Design
import me.tinyoverflow.bookbinder.api.BookbinderScreen
import me.tinyoverflow.bookbinder.api.widget.SettingRow
import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.bookbinder.internal.Config
import me.tinyoverflow.stashbook.client.BookmarkButton
import me.tinyoverflow.stashbook.client.Marker
import me.tinyoverflow.stashbook.client.Session
import me.tinyoverflow.stashbook.client.Settings
import me.tinyoverflow.stashbook.client.SortView
import me.tinyoverflow.stashbook.client.Sorting
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.client.book.BookScreen
import me.tinyoverflow.stashbook.client.book.BookScreen.Tab
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.film.Film
import me.tinyoverflow.stashbook.film.Stage
import me.tinyoverflow.stashbook.mixin.ContainerFrameAccessor
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.InteractionHand
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.world.item.Item
import net.minecraft.world.item.Items
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.copyTo

/** Spielt das Video der Mod und nimmt es in die Datei aus VIDEO auf. */
class VideoGameTest : FabricClientGameTest {
    private lateinit var context: ClientGameTestContext
    private lateinit var game: TestSingleplayerContext
    private lateinit var film: Film

    override fun runTest(context: ClientGameTestContext) {
        this.context = context
        System.getenv("SEEDS")?.let { return Stage.look(context, it, ::shaders) }
        val file = Path(System.getenv("VIDEO") ?: return)
        film = Film(context)
        val height = (System.getenv("VIDEO_HEIGHT") ?: "1080").toInt()
        Stage.create(context, SEED).use { world ->
            game = world
            if (Film.SHORT) context.window(height * 9 / 16, height, height / 768) else context.window(height * 16 / 9, height, height / 360)
            if (Film.SHORT) context.onClient { it.options.fov().set(92) }
            Config.get().setDesign(Design.LIGHT)
            Stage.clear(context, game, GROUND)
            Shed(context, game, GROUND).build()
            shaders()
            run("gamemode survival @a")
            run("advancement grant @a everything")
            context.waitTicks(20)
            // Setzlinge von den gefällten Bäumen
            run("kill @e[type=item]")
            run("clear @a")
            context.onClient { it.gui.toastManager().clear() }
            if (System.getenv("VIDEO_THUMBNAIL") != null) return thumbnail(file)
            view(1.5, 6.0, 176, -6)
            context.waitTicks(200)
            film.start(file)
            try {
                if (Film.SHORT) shorts(System.getenv("SHORT"))
                else {
                    intro()
                    bookmark()
                    search()
                    browse()
                    sort()
                    film.fadeOut(1.2)
                }
                film.stop()
            } catch (error: Throwable) {
                // Minecraft kann beim Schließen der Welt abstürzen und diesen Fehler verdecken.
                error.printStackTrace()
                Film.abort()
                throw error
            }
        }
    }

    private fun shaders() {
        val folder = System.getenv("GALLERY_SHADERS") ?: return
        val pack = Shaders.install(Path(folder)).first()
        context.onClient { Shaders.use(pack.fileName.toString()) }
        context.waitTicks(100)
    }

    private fun run(command: String) = game.server.runCommand(command)

    private fun view(x: Double, z: Double, yaw: Int, pitch: Int) {
        run("tp @a $x $GROUND $z $yaw $pitch")
        context.waitTicks(60)
    }

    private fun spot(x: Double, y: Double, z: Double) = Vec3(x, GROUND + y, z)

    /** Die Vorderseite eines Behälters. */
    private fun front(store: Shed.Store): Vec3 = when {
        store.z == -12 -> spot(store.x + .5, store.y + .5, -11.0)
        store.x == -5 -> spot(-4.1, .55, store.z + 1.0)
        store.x == 5 -> spot(5.0, store.y + .5, store.z + .5)
        else -> spot(store.x + 1.0, .55, -10.1)
    }

    /** Geht über mehrere Punkte, ohne an jedem stehen zu bleiben. */
    private fun walk(pace: Double, vararg way: Pair<Double, Double>) {
        for ((index, goal) in way.withIndex()) {
            film.walk(goal.first, goal.second, pace)
            if (index < way.lastIndex) film.until({
                val player = it.player!!
                Math.hypot(player.x - goal.first, player.z - goal.second) < .9
            }, 300)
        }
    }

    /** Zeigt mit der Maus auf eine Stelle der Buchseite. */
    private fun point(area: Area, x: Double = area.w * .4, y: Double = area.h / 2.0) {
        val (px, py) = context.computeOnClient<Pair<Double, Double>, RuntimeException> { client ->
            val book = client.gui.screen() as BookbinderScreen
            val scale = client.window.guiScale
            book.screenX(area.x + x) * scale to book.screenY(area.y + y) * scale
        }
        film.point(px, py)
    }

    /** Neben das Buch, damit kein Hinweis etwas verdeckt. */
    private fun aside() {
        val (x, y) = context.computeOnClient<Pair<Double, Double>, RuntimeException> { it.window.width * .9 to it.window.height * .62 }
        film.point(x, y)
    }

    private fun tab(tab: Tab) {
        point(context.computeOnClient<Area, RuntimeException> { (it.gui.screen() as BookScreen).getTabArea(tab.id)!! })
        film.click()
    }

    private fun entry(page: (BookScreen) -> XmlPage?, list: String, entry: (BookScreen) -> Any) = point(context.entryArea(page, list, entry))

    private fun close() {
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        film.until({ it.gui.screen() == null }, 20)
    }

    /** Öffnet, was im Fadenkreuz ist. */
    private fun open() {
        context.input.pressKey { it.keyUse }
        film.until({ it.gui.screen() is AbstractContainerScreen<*> }, 40)
        film.hold(.25)
    }

    private fun openBook() {
        context.input.pressKey(StashbookClient.openKey)
        film.until({ it.gui.screen() is BookScreen }, 20)
    }

    /** Kurze Videos im Hochformat, aus denselben Szenen und Sätzen. */
    private fun shorts(name: String) {
        when (name) {
            "1" -> {
                film.cut { view(1.0, 2.5, 178, -4) }
                film.look(spot(.5, 1.8, -9.0), .5)
                question()
                search()
            }
            "2" -> {
                film.cut { rememberAll() }
                pockets()
            }
            else -> {
                film.cut { view(1.0, 1.5, 178, -4) }
                film.look(spot(-2.0, 1.6, -11.0), 1.5)
                film.walk(.5, -5.4, .06)
                film.voice("honest")
                film.cue(3.0)
                film.look(spot(2.5, 1.6, -11.0), 2.2)
                film.pause(.5)
                bookmark()
                film.cut {
                    rememberAll()
                    view(.5, -4.0, 180, -2)
                }
                browse()
            }
        }
        film.title(true)
        film.hold(.3)
        film.voice("links")
        film.pause(1.2)
    }

    private fun intro() {
        film.look(spot(.5, 2.0, -9.0), 2.0)
        film.fadeIn(1.4)
        film.title(true)
        film.walk(.8, 1.5, .035)
        film.hold(3.6)
        film.title(false)
        film.hold(.9)
        question()
    }

    private fun question() {
        film.voice("intro")
        film.walk(.5, -5.4, .06)
        film.cue(3.4)
        film.look(front(Shed.QUARTZ), 1.6)
        film.cue(5.2)
        film.look(spot(2.5, 1.6, -11.0), 2.2)
        film.pause(.4)
    }

    private fun bookmark() {
        film.voice("stash")
        film.walk(.9, -8.3, .06)
        film.look(front(Shed.STONE), 1.4)
        film.arrive()
        film.settle()
        film.pause(.2)
        film.voice("open")
        film.say(null, "Bookmark a chest to remember it")
        open()
        film.cue(1.2)
        val (x, y) = context.computeOnClient<Pair<Double, Double>, RuntimeException> { client ->
            val button = Screens.getWidgets(client.gui.screen()!!).filterIsInstance<BookmarkButton>().single()
            val scale = client.window.guiScale
            (button.x + button.width / 2.0) * scale to (button.y + button.height / 2.0) * scale
        }
        film.point(x, y)
        film.click()
        context.onClient { check(tracked.size == 1) { "Lesezeichen nicht gesetzt" } }
        film.pause(.9)
        close()
        film.look(spot(2.0, 1.9, -11.0), 1.2)
        film.hold(.6)
    }

    /** Hinter dem Bild kommen auch alle anderen Behälter ins Buch, so wie beim Spielen. */
    private fun rememberAll() {
        context.onClient { Settings.autoTrack = true; Settings.toastContainers = false }
        for (store in Shed.STORES) {
            run("tp @a ${store.standX} $GROUND ${store.standZ}")
            context.waitTicks(5)
            context.onClient {
                val block = BlockPos(store.x, GROUND + store.y, store.z)
                it.gameMode!!.useItemOn(it.player!!, InteractionHand.MAIN_HAND, BlockHitResult(Vec3.atCenterOf(block), Direction.UP, block, false))
            }
            context.waitFor { it.gui.screen() is AbstractContainerScreen<*> }
            context.waitTicks(4)
            context.closeContainer()
        }
        context.onClient {
            check(tracked.size == Shed.STORES.size) { "Nur ${tracked.size} Behälter im Buch" }
            Settings.autoTrack = false
        }
    }

    private fun search() {
        film.cut {
            rememberAll()
            view(-9.0, 1.5, 205, -2)
        }
        film.look(spot(-5.0, 1.8, -8.0), 1.6)
        film.walk(-8.8, -1.2, .05)
        film.fadeIn()
        film.voice("search")
        film.say("B", "Search everything you have")
        film.cue(1.9)
        openBook()
        aside()
        film.cue(4.4)
        film.type("quartz")
        film.pause(.4)
        film.voice("found")
        point(context.firstResult())
        film.click()
        film.cue(1.6)
        entry({ it.rightPage }, "containers") { it.locations.last() }
        film.cue(3.2)
        val wanted: (BookScreen) -> Any = { book -> book.locations.first { it.hit.container.name == Shed.QUARTZ.name } }
        entry({ it.rightPage }, "containers", wanted)
        film.pause(.2)
        film.voice("mark")
        film.cue(.6)
        context.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT)
        film.hold(.1)
        context.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT)
        film.hold(.6)
        film.say(null, "Double-click to highlight a chest")
        context.onClient { check(it.gui.screen() !is BookScreen || (it.gui.screen() as BookScreen).locations.any { row -> row.marked }) { "Nicht markiert" } }
        film.pause(.2)
        if (context.computeOnClient<Boolean, RuntimeException> { it.gui.screen() != null }) close()
        film.voice("glow")
        film.look(front(Shed.QUARTZ), 1.2)
        film.pause(.3)
        walk(.075, -8.4 to -3.6, -4.4 to -4.2, -2.4 to -8.0)
        film.look(front(Shed.QUARTZ), 2.4)
        film.arrive()
        film.settle()
        open()
        film.voice("inside")
        slot { it == "quartz" }
        film.pause(1.0)
        close()
        film.hold(.5)
    }

    /** Zeigt auf das erste Item dieser Art. */
    private fun slot(wanted: (String) -> Boolean) {
        val (x, y) = context.computeOnClient<Pair<Double, Double>, RuntimeException> { client ->
            val screen = client.gui.screen() as AbstractContainerScreen<*>
            val frame = screen as ContainerFrameAccessor
            val slot = screen.menu.slots.first { wanted(it.item.item.toString().substringAfter(':')) }
            val scale = client.window.guiScale
            (frame.leftPos + slot.x + 8.0) * scale to (frame.topPos + slot.y + 8.0) * scale
        }
        film.point(x, y)
    }

    private fun browse() {
        film.voice("cats")
        film.say(null, "Browse by category")
        film.look(spot(0.5, 1.7, -11.0), 1.4)
        film.settle()
        openBook()
        tab(Tab.CATEGORIES)
        film.cue(3.0)
        entry({ it.leftPage }, "list") { it.categories.categories[1] }
        film.click()
        aside()
        film.pause(.6)
        film.voice("list")
        film.say(null, "All chests and what is inside")
        tab(Tab.CONTAINERS)
        entry({ it.leftPage }, "containers") { it.containers.containers[2] }
        film.click()
        aside()
        film.pause(.6)
        film.voice("stats")
        film.say(null, "Statistics")
        tab(Tab.STATISTICS)
        aside()
        film.pause(1.2)
        close()
        film.hold(.4)
    }

    /** Volle Taschen: erst alles auf einmal, dann die beiden Ansichten für ein einzelnes Item. */
    private fun sort() {
        pockets()
        modes()
    }

    private fun pockets() {
        film.cut {
            context.onClient { Marker.clear(); Settings.sortView = SortView.INVENTORY }
            POCKETS.forEachIndexed { slot, item -> run("item replace entity @p hotbar.$slot with minecraft:$item") }
            view(1.5, 4.0, 176, -4)
            context.onClient { it.player!!.inventory.selectedSlot = 8 }
        }
        film.look(spot(.5, 1.6, -11.0), 1.6)
        film.walk(.5, -2.6, .06)
        film.fadeIn()
        film.voice("pockets")
        film.pause(.4)
        film.voice("sort")
        film.say("N", "Show where things belong")
        film.cue(.5)
        context.input.pressKey(Sorting.key)
        film.pause(.7)
        film.look(front(Shed.IRON), 1.6)
        film.walk(-2.7, -9.1, .07)
        film.arrive()
        film.settle()
        open()
        film.voice("slots")
        store(Items.IRON_INGOT)
        film.pause(.2)
        close()
        film.look(front(Shed.REDSTONE), 1.0)
        film.hold(.9)
        film.settle()
        open()
        film.voice("done")
        store(Items.REDSTONE)
        film.pause(.3)
        close()
    }

    private fun modes() {
        film.voice("modes")
        film.say(null, "Two more modes in the settings")
        film.cue(1.4)
        showSorting(SortView.BEST) { film.voice("best") }
        film.say(null, "Best: one chest for the item in your hand")
        select(2)
        film.look(spot(.5, 1.5, -11.0), 1.8)
        film.walk(.5, -4.2, .075)
        film.arrive()
        film.settle()
        film.pause(.6)
        film.voice("next")
        select(1)
        film.look(spot(-1.0, .9, -10.5), 1.2)
        film.pause(.8)
        select(8)
        film.voice("all")
        showSorting(SortView.ALL) {}
        film.say(null, "All: blue has the most, red the least")
        select(4)
        // Etwas nach rechts, damit das Item in der Hand keine Kiste verdeckt
        film.look(spot(1.3, 1.5, -11.0), 1.8)
        film.walk(.2, -.6, .075)
        film.hold(1.6)
        film.voice("colors")
        film.arrive()
        film.pause(1.2)
        context.input.pressKey(Sorting.key)
        select(8)
        film.voice("end")
        film.say(null, "Client-side: works on any server")
        film.walk(1.0, 3.0, .06)
        film.look(spot(.5, 2.0, -9.0), 1.6)
        film.cue(6.0)
        film.title(true)
        film.pause(2.2)
    }

    /** Legt ein Item mit Umschalt-Klick in die offene Kiste. */
    private fun store(item: Item) {
        fun carried() = context.computeOnClient<Int, RuntimeException> { it.player!!.inventory.countItem(item) }
        val before = carried()
        val (x, y) = context.computeOnClient<Pair<Double, Double>, RuntimeException> { client ->
            val screen = client.gui.screen() as AbstractContainerScreen<*>
            val frame = screen as ContainerFrameAccessor
            val slot = screen.menu.slots.last { it.item.item === item }
            val scale = client.window.guiScale
            (frame.leftPos + slot.x + 8.0) * scale to (frame.topPos + slot.y + 8.0) * scale
        }
        film.hold(.6)
        film.point(x, y)
        film.hold(.5)
        // Die Testeingabe meldet beim Klick keine Umschalttaste
        context.onClient { client ->
            val screen = client.gui.screen()!!
            val scale = client.window.guiScale.toDouble()
            val event = MouseButtonEvent(x / scale, y / scale, MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOD_SHIFT))
            screen.mouseClicked(event, false)
            screen.mouseReleased(event)
        }
        film.hold(.3)
        context.onClient { check(it.player!!.containerMenu.carried.isEmpty) { "$item hängt an der Maus" } }
        check(carried() < before) { "$item nicht einsortiert" }
    }

    /** Stellt im Einstellungsbuch um, was das Einsortieren zeigt. [chosen] läuft, sobald die Maus auf dem Wert steht. */
    private fun showSorting(view: SortView, chosen: () -> Unit) {
        openBook()
        point(context.onSettings { checkNotNull((it as BookScreen).settingsTabArea) })
        film.click()
        film.hold(.3)
        point(context.categoryArea(Category.MARKING))
        film.click()
        film.hold(.3)
        val row = context.setting<SettingRow>(1)
        val field = context.areaOf(row)
        point(field, field.w - 34.0)
        film.click()
        val note = context.onSettings { checkNotNull(row.overlay) }
        context.waitFor { note.acceptsClick(true) }
        film.hold(.2)
        val sheet = context.onSettings { note.area }
        point(sheet, sheet.w * .5, sheet.h * (view.ordinal + .5) / SortView.entries.size)
        chosen()
        film.hold(1.0)
        film.click()
        context.onClient { check(Settings.sortView == view) { "Noch ${Settings.sortView}" } }
        film.hold(.8)
        // Erst zurück ins Buch, dann ins Spiel
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        film.hold(.15)
        close()
    }

    private fun select(slot: Int) = context.input.pressKey { it.keyHotbarSlots[slot] }

    /** Für das Vorschaubild: das Lagerhaus mit leuchtenden Kisten aus mehreren Blickwinkeln. */
    private fun thumbnail(file: Path) {
        rememberAll()
        view(.5, 0.0, 180, 0)
        context.onClient { client ->
            for (container in tracked.filter { it.name == "Building" }) Marker.mark(Session.stash!!, Hit(container, 0, container.places.first(), 0, false))
            client.gui.toastManager().clear()
            client.gui.hud.toggle()
        }
        listOf(listOf(-1.0, 1.0, 187.0, 3.0), listOf(-1.5, -1.5, 190.0, 4.0), listOf(-2.0, 3.0, 192.0, 2.0), listOf(-.5, -4.0, 192.0, 8.0)).forEachIndexed { index, (x, z, yaw, pitch) ->
            view(x, z, yaw.toInt(), pitch.toInt())
            context.takeScreenshot("thumbnail-$index").copyTo(file.resolveSibling("$index-${file.fileName}"), overwrite = true)
        }
    }

    private companion object {
        val POCKETS = listOf("redstone 37", "oak_log 23", "copper_ingot 41", "iron_ingot 18", "quartz 29", "cobblestone 64")
        const val SEED = "8034439"
        const val GROUND = 71
    }
}
