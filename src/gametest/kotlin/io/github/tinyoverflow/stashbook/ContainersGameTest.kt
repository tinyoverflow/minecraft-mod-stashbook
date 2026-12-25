package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.bookbinder.api.Design
import io.github.tinyoverflow.bookbinder.api.Skins
import io.github.tinyoverflow.stashbook.client.Settings
import io.github.tinyoverflow.stashbook.client.book.BookScreen
import io.github.tinyoverflow.stashbook.client.book.BookScreen.Tab
import io.github.tinyoverflow.stashbook.client.book.ContentsPage
import io.github.tinyoverflow.stashbook.core.BlockPoint
import io.github.tinyoverflow.stashbook.core.HitGroup
import io.github.tinyoverflow.stashbook.core.Stash
import io.github.tinyoverflow.stashbook.core.StashState
import io.github.tinyoverflow.stashbook.core.WorldKey
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext

/** Die Seite mit allen Behältern. */
class ContainersGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.worldBuilder().create().use {
            context.window(1680, 944, 4)
            for (design in Design.entries) {
                Skins.setDesign(design)
                open(context)
                context.takeScreenshot("containers-${design.name.lowercase()}")
            }
            Skins.setDesign(Design.LIGHT)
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
        val area = BookScreen.tabArea(tab)
        context.click(area.centerX, area.centerY)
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
        // Überschrift 14, danach Zeilen zu je 22.
        context.click(80.0, 49.0 + 14 + 22 + 11)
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
        tab(context, Tab.SETTINGS)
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
        val button = ContentsPage.REMOVE_BUTTON
        repeat(2) { context.click(button.centerX, button.centerY) }
        context.book { book ->
            check(book.stock.none { it.id == first }) { "Nicht entfernt" }
            check(book.opened?.id == second) { "Danach offen: ${book.opened}" }
        }
        context.click(button.centerX, button.centerY)
        context.book { check(it.stock.any { container -> container.id == second }) { "Rückfrage gilt noch vom vorigen Behälter" } }
    }

    private fun empty(context: ClientGameTestContext) {
        context.setScreen { BookScreen(Stash(StashState("leer")), WorldKey("leer", "minecraft:overworld", 1), BlockPoint(0, 64, 0)) }
        context.waitTick()
        tab(context, Tab.CONTAINERS)
        context.book { check(it.isEmpty && it.opened == null) { "Nicht leer" } }
        context.takeScreenshot("containers-empty")
    }
}
