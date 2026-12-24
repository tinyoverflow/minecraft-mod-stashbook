package io.github.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import io.github.tinyoverflow.stashbook.client.ContainerWatch
import io.github.tinyoverflow.stashbook.client.Settings
import io.github.tinyoverflow.stashbook.client.book.BookScreen
import io.github.tinyoverflow.stashbook.client.book.ContentsPage
import io.github.tinyoverflow.stashbook.client.skin.Design
import io.github.tinyoverflow.stashbook.core.BlockPoint
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.Place
import io.github.tinyoverflow.stashbook.core.SlotEntry
import io.github.tinyoverflow.stashbook.core.Stash
import io.github.tinyoverflow.stashbook.core.StashState
import io.github.tinyoverflow.stashbook.core.StorageKind
import io.github.tinyoverflow.stashbook.core.StoredContainer
import io.github.tinyoverflow.stashbook.core.WorldKey
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.Items
import java.time.Instant

/** Das Buch mit wirklich erfassten Behältern, vom Öffnen der Truhe bis nach dem Neustart. */
class StoredBookGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        Settings.design = Design.LIGHT
        val save = context.worldBuilder().create().use { game ->
            context.window(1680, 944, 4)
            context.platform(game)
            emptyBook(context)
            fillChest(context, game)
            search(context)
            contents(context)
            game.worldSave
        }
        save.open().use {
            context.waitFor { it.player != null }
            search(context)
            remove(context)
        }
        context.worldBuilder().create().use { manyContainers(context) }
    }

    private fun pressB(context: ClientGameTestContext) {
        context.closeScreen()
        context.input.pressKey(InputConstants.KEY_B)
        context.waitForScreen(BookScreen::class.java)
        context.input.setCursorPos(1.0, 1.0)
        context.waitTick()
    }

    private fun type(context: ClientGameTestContext, text: String) {
        context.input.typeChars(text)
        context.waitTick()
    }

    private fun emptyBook(context: ClientGameTestContext) {
        pressB(context)
        context.book { check(it.results.isEmpty() && it.isEmpty) { "Buch ist nicht leer" } }
        context.takeScreenshot("stored-empty")
        context.closeScreen()
    }

    private fun fillChest(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.place(game, 2, 0, "minecraft:chest{CustomName:\"Werkstatt\"}")
        val items = listOf(
            "minecraft:diamond_sword[enchantments={\"minecraft:sharpness\":5},custom_name=\"Klinge\"]",
            "minecraft:enchanted_book[stored_enchantments={\"minecraft:mending\":1}]",
            "minecraft:enchanted_book[stored_enchantments={\"minecraft:sharpness\":3}]",
            "minecraft:potion[potion_contents=\"minecraft:healing\"]",
            "minecraft:red_shulker_box[container=[{slot:0,item:{id:\"minecraft:diamond\",count:27}}," +
                "{slot:1,item:{id:\"minecraft:enchanted_book\",components:{\"minecraft:stored_enchantments\":{\"minecraft:unbreaking\":2}}}}]]",
            "minecraft:cobblestone 64",
        )
        items.forEachIndexed { slot, item -> game.server.runCommand("item replace block 2 $FLOOR 0 container.$slot with $item") }
        context.waitTicks(3)
        context.openAt(2, 0)
        context.onClient {
            ContainerWatch.toggle(ContainerWatch.active!!)
            check(tracked.single().slots.size == items.size) { "Plätze: ${tracked.single().slots}" }
        }
        context.closeContainer()
    }

    private fun search(context: ClientGameTestContext) {
        pressB(context)
        type(context, "diamant")
        context.book { book ->
            check(book.results.map { it.item.id to it.count } == listOf("minecraft:diamond" to 27L, "minecraft:diamond_sword" to 1L)) { "${book.results}" }
            val hit = book.groups.single().hits.single()
            check(hit.packed && hit.container.name == "Werkstatt" && hit.distance == 2) { "$hit" }
        }
        context.point(290.0, 52.0)
        context.takeScreenshot("stored-packed")
        pressB(context)
        type(context, "verzaubertes buch")
        context.book { book ->
            val names = book.results.map { book.nameOf(it.item) }.toSet()
            check(names == setOf("Verzaubertes Buch: Reparatur", "Verzaubertes Buch: Schärfe III", "Verzaubertes Buch: Haltbarkeit II")) { "$names" }
        }
        context.takeScreenshot("stored-books")
    }

    private fun contents(context: ClientGameTestContext) {
        pressB(context)
        type(context, "diamant")
        context.click(BookScreen.CONTENTS_BUTTON.centerX, BookScreen.CONTENTS_BUTTON.centerY)
        context.point(213.0 + 9, 36.0 + 9)
        context.takeScreenshot("stored-contents")
        context.book { book ->
            val stack = checkNotNull(book.openedStack(0)) { "Schwert fehlt" }
            check(stack.`is`(Items.DIAMOND_SWORD) && stack.hasFoil() && stack.hoverName.string == "Klinge") { "$stack" }
        }
        context.closeScreen()
    }

    private fun remove(context: ClientGameTestContext) {
        pressB(context)
        type(context, "diamant")
        context.click(BookScreen.CONTENTS_BUTTON.centerX, BookScreen.CONTENTS_BUTTON.centerY)
        val button = ContentsPage.REMOVE_BUTTON
        context.click(button.centerX, button.centerY)
        context.onClient { check(tracked.size == 1) { "Ohne Rückfrage entfernt" } }
        context.takeScreenshot("stored-remove")
        // Ein Klick woandershin nimmt die Rückfrage zurück.
        context.click(300.0, 150.0)
        context.click(button.centerX, button.centerY)
        context.onClient { check(tracked.size == 1) { "Rückfrage bleibt nach anderem Klick stehen" } }
        context.click(button.centerX, button.centerY)
        context.onClient { check(tracked.isEmpty()) { "Nicht entfernt" } }
        context.book { check(it.opened == null && it.results.isEmpty() && it.query == "diamant") { "Buch zeigt alten Stand" } }
        context.closeScreen()
    }

    private fun manyContainers(context: ClientGameTestContext) = context.onClient { client ->
        val world = WorldKey("viel", "minecraft:overworld", 1)
        val ids = BuiltInRegistries.ITEM.keySet().map { it.toString() }.filter { it != "minecraft:air" }
        val stock = List(5000) { n ->
            StoredContainer(
                "c$n", "viel", "g", listOf(Place(world, BlockPoint(n, 64, n % 100))), StorageKind.CHEST, null, 27,
                List(27) { SlotEntry(it, ItemKey(ids[(n * 27 + it) % ids.size]), 64) }, Instant.now(),
            )
        }
        val book = BookScreen(Stash(StashState(world.server, stock)), world, BlockPoint(0, 64, 0))
        client.gui.setScreen(book)
        book.search("e")
        val times = listOf("s", "st", "ste", "stei", "stein").map { text ->
            val start = System.nanoTime()
            book.search(text)
            (System.nanoTime() - start) / 1_000_000
        }
        client.gui.setScreen(null)
        check(times.max() < 50) { "Suche dauert $times ms" }
    }
}
