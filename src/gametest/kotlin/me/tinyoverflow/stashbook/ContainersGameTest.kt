package me.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.bookbinder.api.Design
import me.tinyoverflow.bookbinder.internal.Config
import me.tinyoverflow.stashbook.client.Settings
import me.tinyoverflow.stashbook.client.book.BookScreen
import me.tinyoverflow.stashbook.client.book.BookScreen.Tab
import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.HitGroup
import me.tinyoverflow.stashbook.core.Stash
import me.tinyoverflow.stashbook.core.StashState
import me.tinyoverflow.stashbook.core.WorldKey
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext

/** Die Seite mit allen Behältern. */
class ContainersGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.worldBuilder().create().use {
            context.window(1680, 944, 4)
            for (design in Design.entries) {
                Config.get().setDesign(design)
                open(context)
                context.takeScreenshot("containers-${design.name.lowercase()}")
            }
            Config.get().setDesign(Design.LIGHT)
            groups(context)
            filter(context)
            queriesPerTab(context)
            remove(context)
            empty(context)
        }
    }

    private fun open(context: ClientGameTestContext) {
        context.openBook()
        tab(context, Tab.CONTAINERS)
    }

    private fun tab(context: ClientGameTestContext, tab: Tab) {
        context.openTab(tab)
        context.input.setCursorPos(1.0, 1.0)
        context.waitTick()
    }

    private fun groups(context: ClientGameTestContext) {
        open(context)
        context.book { book ->
            val groups = book.containers.groups
            check(groups.first() is HitGroup.Current && groups.size > 1) { "Gruppen: $groups" }
            check(groups.sumOf { it.hits.size } == book.stock.size) { "Behälter fehlen" }
            val first = groups.first().hits.first()
            check(book.opened?.id == first.container.id) { "Rechts steht ${book.opened}" }
            check(first.count == first.container.slots.size.toLong()) { "Füllstand: $first" }
        }
        context.clickLeftEntry("containers") { it.containers.containers[1] }
        context.book { check(it.opened?.id == it.containers.groups.first().hits[1].container.id) { "Zweite Zeile öffnet ${it.opened}" } }
    }

    private fun filter(context: ClientGameTestContext) {
        open(context)
        context.input.typeChars("quarzl")
        context.waitTick()
        context.book { book ->
            check(book.containers.groups.flatMap { it.hits }.map { it.container.name }.distinct() == listOf("Quarzlager")) { "${book.containers.groups}" }
            check(book.opened?.name == "Quarzlager") { "Rechts: ${book.opened}" }
        }
        context.takeScreenshot("containers-filter")
        context.input.typeChars("xyz")
        context.waitTick()
        context.book { check(it.opened == null && it.containers.groups.isEmpty()) { "Treffer für Unsinn" } }
    }

    private fun queriesPerTab(context: ClientGameTestContext) {
        context.openBook()
        context.input.typeChars("quarz")
        tab(context, Tab.CONTAINERS)
        context.book { check(it.containers.query.isEmpty() && it.query == "quarz") { "Suchtext wandert mit" } }
        context.input.typeChars("lager")
        tab(context, Tab.SEARCH)
        context.book { check(it.query == "quarz" && it.containers.query == "lager" && it.results.size == 5) { "${it.query}/${it.containers.query}" } }
        context.openSettings(Category.CAPTURE)
        context.input.pressKey(InputConstants.KEY_ESCAPE)
        context.waitTicks(2)
        tab(context, Tab.CONTAINERS)
        context.input.typeChars("x")
        context.waitTick()
        context.book { check(it.containers.query == "lagerx") { it.containers.query } }
    }

    private fun remove(context: ClientGameTestContext) {
        open(context)
        val (first, second) = context.computeOnClient<List<String>, RuntimeException> { client ->
            (client.gui.screen() as BookScreen).containers.groups.first().hits.take(2).map { it.container.id }
        }
        context.confirm()
        context.book { book ->
            check(book.stock.none { it.id == first }) { "Nicht entfernt" }
            check(book.opened?.id == second) { "Danach offen: ${book.opened}" }
        }
        context.ask()
        context.dismiss()
        context.book { check(it.stock.any { container -> container.id == second }) { "Ohne Bestätigung entfernt" } }
    }

    private fun empty(context: ClientGameTestContext) {
        context.setScreen { BookScreen(Stash(StashState("leer")), WorldKey("leer", "minecraft:overworld", 1), BlockPoint(0, 64, 0)) }
        context.waitTick()
        tab(context, Tab.CONTAINERS)
        context.book { check(it.isEmpty && it.opened == null) { "Nicht leer" } }
        context.takeScreenshot("containers-empty")
    }
}
