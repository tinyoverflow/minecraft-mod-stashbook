package me.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.bookbinder.api.Design
import me.tinyoverflow.bookbinder.api.Skins
import me.tinyoverflow.bookbinder.internal.Config
import me.tinyoverflow.stashbook.client.BookmarkButton
import me.tinyoverflow.stashbook.client.ContainerWatch
import me.tinyoverflow.stashbook.client.Notices
import me.tinyoverflow.stashbook.client.Settings
import kotlin.io.path.deleteExisting
import kotlin.io.path.name
import kotlin.io.path.writeText
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.world.inventory.ContainerInput
import java.nio.file.Files

/** Lesezeichen an echten Behältern und die Einstellungen dazu. */
class BookmarkGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        settingsFile(context)
        adoptsOldDesign(context)
        context.worldBuilder().create().use { game ->
            context.platform(game)
            context.window(1680, 944, 4)
            toggles(context, game)
            carriedItemStays(context)
            enderChestAndFurnace(context, game)
            smallWindow(context, game)
            automatic(context, game)
        }
    }

    private fun button(client: Minecraft): BookmarkButton? =
        Screens.getWidgets(client.gui.screen()!!).filterIsInstance<BookmarkButton>().singleOrNull()

    private fun clickBookmark(context: ClientGameTestContext) {
        val (x, y) = context.computeOnClient<Pair<Double, Double>, RuntimeException> {
            val button = checkNotNull(button(it)) { "Lesezeichen fehlt" }
            (button.x + button.width / 2.0) * it.window.guiScale to (button.y + button.height / 2.0) * it.window.guiScale
        }
        context.input.setCursorPos(x, y)
        context.waitTick()
        context.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT)
        context.waitTick()
        context.input.setCursorPos(1.0, 1.0)
        context.waitTick()
    }

    private fun toggles(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.place(game, 2, 0, "minecraft:chest{Items:[{Slot:0b,id:\"minecraft:stone\",count:5}]}")
        context.openAt(2, 0)
        context.input.setCursorPos(1.0, 1.0)
        context.onClient { check(tracked.isEmpty() && !button(it)!!.tracked) { "Ohne Klick erfasst" } }
        context.takeScreenshot("bookmark-off")
        clickBookmark(context)
        context.onClient { check(tracked.size == 1 && button(it)!!.tracked) { "Klick erfasst nicht" } }
        context.expectToast(Notices.CONTAINERS, "Ins Buch aufgenommen: Truhe")
        context.takeScreenshot("bookmark-on")
        clickBookmark(context)
        context.onClient { check(tracked.isEmpty() && !button(it)!!.tracked) { "Zweiter Klick entfernt nicht" } }
        context.expectToast(Notices.CONTAINERS, "Aus dem Buch entfernt: Truhe")
        context.closeContainer()
        context.onClient { check(tracked.isEmpty()) { "Schließen erfasst wieder" } }
    }

    private fun carriedItemStays(context: ClientGameTestContext) {
        context.openAt(2, 0)
        context.onClient {
            val player = it.player!!
            it.gameMode!!.handleContainerInput(player.containerMenu.containerId, 0, 0, ContainerInput.PICKUP, player)
        }
        context.waitTicks(2)
        // Minecraft übergeht das erste Loslassen in einer neuen Ansicht, erst das zweite zählt.
        repeat(2) { clickBookmark(context) }
        context.onClient { check(it.player!!.containerMenu.carried.count == 5) { "Item am Mauszeiger ging verloren" } }
        context.closeContainer()
    }

    private fun enderChestAndFurnace(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.place(game, 0, 2, "minecraft:ender_chest")
        context.openAt(0, 2)
        context.onClient { check(button(it) != null) { "Endertruhe ohne Lesezeichen" } }
        context.closeContainer()
        context.place(game, 0, 2, "minecraft:furnace")
        context.openAt(0, 2)
        context.onClient { check(button(it) == null) { "Ofen mit Lesezeichen" } }
        context.closeContainer()
    }

    private fun smallWindow(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.place(game, 2, 0, "minecraft:chest[facing=west,type=right]")
        context.place(game, 2, 1, "minecraft:chest[facing=west,type=left]")
        context.openAt(2, 0)
        context.window(640, 480, 2)
        context.input.setCursorPos(1.0, 1.0)
        context.takeScreenshot("bookmark-small")
        context.onClient { client ->
            val button = checkNotNull(button(client)) { "Lesezeichen fehlt nach Größenänderung" }
            val screen = client.gui.screen() as AbstractContainerScreen<*>
            check(button.x >= 0 && button.y >= 0 && button.right <= screen.width && button.bottom <= screen.height) { "Außerhalb: ${button.rectangle}" }
            val right = screen.menu.slots.maxOf { it.x } + 18
            check(button.x >= (screen.width - 176) / 2 + right) { "Lesezeichen liegt auf Plätzen" }
        }
        context.window(1680, 944, 4)
        context.closeContainer()
        context.onClient { check(ContainerWatch.active == null) { "Schließen nach Größenänderung nicht bemerkt" } }
        context.place(game, 2, 1, "minecraft:air")
        context.place(game, 2, 0, "minecraft:air")
    }

    private fun automatic(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.onClient { Settings.autoTrack = true }
        context.place(game, 0, 2, "minecraft:barrel{Items:[{Slot:0b,id:\"minecraft:dirt\",count:1}]}")
        context.openAt(0, 2)
        context.onClient { check(tracked.size == 1) { "Automatik erfasst nicht" } }
        clickBookmark(context)
        context.closeContainer()
        context.openAt(0, 2)
        context.onClient { check(tracked.isEmpty()) { "Automatik ignoriert das Entfernen von Hand" } }
        clickBookmark(context)
        context.closeContainer()
        context.place(game, 0, 2, "minecraft:barrel{Items:[{Slot:0b,id:\"minecraft:dirt\",count:1},{Slot:1b,id:\"minecraft:sand\",count:1}]}")
        game.server.runCommand("item replace block 0 $FLOOR 2 container.5 with minecraft:glass 9")
        context.waitTicks(2)
        context.openAt(0, 2)
        context.closeContainer()
        context.onClient {
            check(tracked.single().slots.any { slot -> slot.count == 9 }) { "Wird nicht mehr aktualisiert: ${tracked.single()}" }
            Settings.autoTrack = false
        }
    }

    private fun settingsFile(context: ClientGameTestContext) = context.onClient {
        val file = Settings.file
        Settings.autoTrack = true
        Settings.save()
        Settings.autoTrack = false
        Settings.load()
        check(Settings.autoTrack) { "Einstellungen gehen verloren" }

        file.writeText("{kaputt")
        Settings.load()
        check(!Settings.autoTrack) { "Keine Standardwerte" }
        check(Files.list(file.parent).use { all -> all.anyMatch { it.name == "stashbook.json.broken" } }) { "Kaputte Datei nicht aufgehoben" }
    }

    /** Bis 0.3.0 stand das Design in den Einstellungen von Stashbook, seitdem gilt es für alle Mods mit Bookbinder. */
    private fun adoptsOldDesign(context: ClientGameTestContext) = context.onClient {
        val file = Settings.file
        fun adopted(design: String): Design? {
            var adopted: Design? = null
            file.writeText("""{"autoTrack": true, "design": "$design"}""")
            Settings.load { adopted = it }
            check(Settings.autoTrack) { "Übrige Werte gehen verloren" }
            return adopted
        }
        check(adopted("DARK") == Design.DARK) { "Design nicht übernommen" }
        check(adopted("GOLD") == null) { "Unbekanntes Design übernommen" }

        Config.get().setDesign(Design.LIGHT)
        file.writeText("""{"design": "DARK"}""")
        Settings.load()
        check(Skins.getDesign() == Design.LIGHT) { "Neue Wahl überschrieben" }
        file.deleteExisting()
        Settings.load()
    }
}
