package io.github.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import io.github.tinyoverflow.bookbinder.api.Design
import io.github.tinyoverflow.bookbinder.api.Skins
import io.github.tinyoverflow.bookbinder.internal.PackSkin
import io.github.tinyoverflow.bookbinder.internal.PaperSkin
import io.github.tinyoverflow.bookbinder.internal.SkinManager
import io.github.tinyoverflow.stashbook.client.book.BookScreen
import io.github.tinyoverflow.stashbook.client.book.BookScreen.Tab
import io.github.tinyoverflow.stashbook.client.book.SettingsPage
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.PackLocationInfo
import net.minecraft.server.packs.PackResources
import net.minecraft.server.packs.repository.PackSource
import net.minecraft.server.packs.resources.Resource
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.ResourceMetadata
import java.util.Optional

/** Prüft Designwahl, Wechsel der Resource Packs bei offenem Buch und den Schutz vor Server-Packs. */
class DesignGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.worldBuilder().create().use {
            context.window(1680, 944, 4)
            tabsLeaveRoom()
            chooseInSettings(context)
            screenshots(context)
            survivesReload(context)
            ignoresServerPack(context)
            survivesBrokenPack(context)
            settingsIgnoreTyping(context)
            commandsStayLocal(context)
        }
        Skins.setDesign(Design.LIGHT)
    }

    /** Icons sollen weder den Einband noch den Rand ihres Reiters berühren. */
    private fun tabsLeaveRoom() {
        for (index in Tab.entries) for (active in listOf(true, false)) {
            val tab = BookScreen.tabArea(index)
            val icon = BookScreen.tabIcon(index, active)
            check(icon.x + icon.w <= -3) { "Icon $index ragt an das Buch: $icon" }
            check(icon.y - tab.y >= 3 && tab.y + tab.h - icon.y - icon.h >= 3) { "Icon $index berührt den Rand: $icon in $tab" }
        }
    }

    private fun chooseInSettings(context: ClientGameTestContext) {
        context.openBook()
        context.click(BookScreen.tabArea(Tab.SETTINGS).centerX, BookScreen.tabArea(Tab.SETTINGS).centerY)
        context.category(SettingsPage.Category.LOOK)
        context.takeScreenshot("settings-light")
        for (design in listOf(Design.DARK, Design.PACK, Design.LIGHT)) {
            val row = SettingsPage.area(design)
            context.click(row.centerX, row.centerY)
            context.onClient { check(Skins.getDesign() == design) { "$design erwartet, ist ${Skins.getDesign()}" } }
        }
        context.click(BookScreen.tabArea(Tab.SEARCH).centerX, BookScreen.tabArea(Tab.SEARCH).centerY)
        context.input.typeChars("quarz")
        context.waitTick()
        context.book { check(it.results.size == 5) { "Suche nach den Einstellungen ohne Fokus: '${it.query}'" } }
    }

    private fun screenshots(context: ClientGameTestContext) {
        for (design in listOf(Design.DARK, Design.PACK)) {
            Skins.setDesign(design)
            context.designShots("book-${design.name.lowercase()}")
            context.window(640, 480, 2)
            context.openBook()
            context.takeScreenshot("book-${design.name.lowercase()}-small")
            context.window(1680, 944, 4)
        }
    }

    private fun survivesReload(context: ClientGameTestContext) {
        Skins.setDesign(Design.PACK)
        context.openBook()
        val before = Skins.active()
        // Auf halben Pixeln zeigen die Kachelgrenzen der Pack-Texturen helle Linien.
        context.book {
            val scale = it.minecraftScale()
            val (x, y) = it.toScreen(0.0, 0.0)
            check(isWhole(x * scale) && isWhole(y * scale)) { "Buch beginnt bei ${x * scale}, ${y * scale}" }
        }
        context.reloadPacks()
        context.onClient {
            check(it.gui.screen() is BookScreen) { "Buch nach dem Neuladen geschlossen" }
            check(Skins.active() is PackSkin && Skins.active() !== before) { "Farben nicht neu bestimmt" }
        }
    }

    private fun ignoresServerPack(context: ClientGameTestContext) {
        for (source in listOf(PackSource.SERVER, PackSource.WORLD)) {
            context.onClient { client ->
                SkinManager.reload(foreignSlot(client.resourceManager, source))
                check(Skins.isServerOverride() && Skins.active() is PaperSkin) { "Server-Pack wird benutzt" }
            }
        }
        context.openBook()
        context.click(BookScreen.tabArea(Tab.SETTINGS).centerX, BookScreen.tabArea(Tab.SETTINGS).centerY)
        context.category(SettingsPage.Category.LOOK)
        context.takeScreenshot("settings-server-pack")
        context.onClient {
            SkinManager.reload(it.resourceManager)
            check(!Skins.isServerOverride() && Skins.active() is PackSkin) { "Schutz bleibt nach dem Verlassen aktiv" }
        }
    }

    /** Eine Ausnahme hier ließe Minecraft alle Resource Packs abwählen. */
    private fun survivesBrokenPack(context: ClientGameTestContext) {
        context.onClient { client ->
            val real = client.resourceManager
            SkinManager.reload(object : ResourceManager by real {
                override fun getResource(id: Identifier): Optional<Resource> = real.getResource(id).map { resource ->
                    if (id.path != "textures/gui/sprites/popup/background.png") return@map resource
                    Resource(resource.source(), { resource.open() }, { ResourceMetadata.fromJsonStream("{ kaputt".byteInputStream()) })
                }
            })
            check(Skins.active() is PaperSkin) { "Kaputtes Pack wird benutzt" }
            SkinManager.reload(real)
            check(Skins.active() is PackSkin) { "Pack-Design kommt nicht zurück" }
        }
    }

    private fun settingsIgnoreTyping(context: ClientGameTestContext) {
        context.openBook()
        context.click(BookScreen.tabArea(Tab.SETTINGS).centerX, BookScreen.tabArea(Tab.SETTINGS).centerY)
        context.input.pressKey(InputConstants.KEY_TAB)
        context.input.typeChars("quarz")
        context.waitTick()
        context.book { check(it.query.isEmpty()) { "Verdecktes Suchfeld nimmt Eingaben an: '${it.query}'" } }
    }

    /** Befehle ohne eigene Ausführung reicht Fabric an den Server weiter. */
    private fun commandsStayLocal(context: ClientGameTestContext) {
        context.onClient {
            val stashbook = checkNotNull(ClientCommands.getActiveDispatcher()).root.getChild("stashbook")
            check(stashbook.command != null) { "/stashbook geht an den Server" }
            check(stashbook.getChild("world").command != null) { "/stashbook world geht an den Server" }
        }
    }

    /** Tut so, als käme nur der Platz-Hintergrund aus einem Pack mit der Herkunft [source]. */
    private fun foreignSlot(real: ResourceManager, source: PackSource) = object : ResourceManager by real {
        override fun getResource(id: Identifier): Optional<Resource> {
            val resource = real.getResource(id)
            if (id.path != "textures/gui/sprites/container/slot.png") return resource
            val pack = object : PackResources by resource.get().source() {
                override fun location() = PackLocationInfo("foreign", Component.literal("foreign"), source, Optional.empty())
            }
            return Optional.of(Resource(pack, { resource.get().open() }))
        }
    }
}

private fun BookScreen.minecraftScale() = net.minecraft.client.Minecraft.getInstance().window.guiScale.toDouble()
private fun isWhole(value: Double) = kotlin.math.abs(value - Math.rint(value)) < 0.001

internal fun ClientGameTestContext.designShots(prefix: String) {
    openBook()
    takeScreenshot("$prefix-grid")
    input.typeChars("kupfer")
    waitTick()
    takeScreenshot("$prefix-list")
    click(BookScreen.CONTENTS_BUTTON.centerX, BookScreen.CONTENTS_BUTTON.centerY)
    input.setCursorPos(1.0, 1.0)
    takeScreenshot("$prefix-contents")
    for (tab in listOf(Tab.CATEGORIES, Tab.CONTAINERS, Tab.STATISTICS, Tab.SETTINGS)) {
        click(BookScreen.tabArea(tab).centerX, BookScreen.tabArea(tab).centerY)
        input.setCursorPos(1.0, 1.0)
        takeScreenshot("$prefix-${tab.name.lowercase()}")
    }
}

internal fun ClientGameTestContext.reloadPacks() {
    val reload = computeOnClient<java.util.concurrent.CompletableFuture<Void>, RuntimeException> { it.reloadResourcePacks() }
    waitFor({ reload.isDone && it.gui.overlay() == null }, 2400)
    waitTick()
}
