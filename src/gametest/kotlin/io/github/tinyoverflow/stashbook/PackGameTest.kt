package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.stashbook.client.skin.Design
import io.github.tinyoverflow.stashbook.client.skin.PackSkin
import io.github.tinyoverflow.stashbook.client.skin.Skins
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.loader.api.FabricLoader
import kotlin.io.path.Path
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.nameWithoutExtension

/** Fotografiert das Buch mit jedem Resource Pack aus dem Ordner STASHBOOK_TEST_PACKS. Ohne die Variable passiert nichts. */
class PackGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        val source = System.getenv("STASHBOOK_TEST_PACKS")?.let(::Path) ?: return
        val packs = source.listDirectoryEntries("*.zip").sorted()
        check(packs.isNotEmpty()) { "Keine Packs in $source" }
        val folder = FabricLoader.getInstance().gameDir.resolve("resourcepacks").createDirectories()
        packs.forEach { it.copyTo(folder.resolve(it.name), overwrite = true) }

        context.useGerman()
        context.worldBuilder().create().use { game ->
            context.platform(game)
            context.place(game, 2, 0, "minecraft:chest")
            context.window(1680, 944, 4)
            val before = context.computeOnClient<List<String>, RuntimeException> { it.resourcePackRepository.selectedIds.toList() }
            for (pack in packs) {
                context.select(before + "file/${pack.name}")
                context.onClient { check(!Skins.serverOverride) { "${pack.name} gilt als Server-Pack" } }
                val name = pack.nameWithoutExtension.lowercase().replace(Regex("[^a-z0-9]+"), "-")
                for (design in Design.entries) {
                    Skins.design = design
                    context.designShots("pack-$name-${design.name.lowercase()}")
                }
                context.closeScreen()
                context.openAt(2, 0)
                context.input.setCursorPos(1.0, 1.0)
                context.takeScreenshot("pack-$name-bookmark")
                context.closeContainer()
                context.onClient { check(Skins.active() is PackSkin) { "${pack.name}: Pack-Design nicht aktiv" } }
            }
            context.select(before)
        }
        Skins.design = Design.LIGHT
    }

    private fun ClientGameTestContext.select(ids: List<String>) {
        onClient {
            it.resourcePackRepository.reload()
            it.resourcePackRepository.setSelected(ids)
            val missing = ids - it.resourcePackRepository.selectedIds.toSet()
            check(missing.isEmpty()) { "Pack nicht gefunden: $missing" }
        }
        reloadPacks()
    }
}
