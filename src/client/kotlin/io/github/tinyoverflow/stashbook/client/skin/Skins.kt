package io.github.tinyoverflow.stashbook.client.skin

import io.github.tinyoverflow.stashbook.client.Settings
import io.github.tinyoverflow.stashbook.client.StashbookClient
import net.minecraft.server.packs.repository.PackSource
import net.minecraft.server.packs.resources.ResourceManager

enum class Design { LIGHT, DARK, PACK }

/** Liefert das gewählte Design und bestimmt es nach jedem Pack-Wechsel neu. */
object Skins {
    private val light = PaperSkin("light")
    private val dark = PaperSkin("dark")
    private var pack: PackSkin? = null

    var design: Design by Settings::design

    /** Ein Server-Pack verändert die GUI. Dann ersetzt das helle Buch das Pack-Design. */
    var serverOverride = false
        private set

    fun active(): BookSkin = when (design) {
        Design.LIGHT -> light
        Design.DARK -> dark
        Design.PACK -> pack.takeUnless { serverOverride } ?: light
    }

    fun reload(manager: ResourceManager) {
        serverOverride = PackSkin.TEXTURES.any { texture ->
            val source = manager.getResource(texture).map { it.source().location().source() }.orElse(null)
            source == PackSource.SERVER || source == PackSource.WORLD
        }
        pack = try {
            PackSkin(manager)
        } catch (e: Exception) {
            // Auch ungültige Metadaten: Eine Ausnahme beim Neuladen ließe Minecraft alle Packs abwählen.
            StashbookClient.LOGGER.warn("GUI-Texturen des Resource Packs sind nicht lesbar, das helle Buch springt ein", e)
            null
        }
    }
}
