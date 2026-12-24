package io.github.tinyoverflow.stashbook.client.skin

import com.mojang.blaze3d.platform.NativeImage
import io.github.tinyoverflow.stashbook.core.averageColor
import io.github.tinyoverflow.stashbook.core.averageLuminance
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.resources.metadata.gui.GuiMetadataSection
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.resources.ResourceManager

/**
 * Buch aus den dehnbaren GUI-Sprites des aktiven Resource Packs.
 * Die Schriftfarben richten sich nach der gemessenen Helligkeit, Packs müssen nichts vorbereiten.
 */
class PackSkin(manager: ResourceManager) : BookSkin {
    override val page = colors(averageLuminance(center(manager, PANEL)) < DARK_PANEL)
    override val list = colors(averageLuminance(center(manager, LIST)) < DARK_LIST)
    override val field = Ink(rgb(0xe0e0e0), shadow = true)
    override val fieldHint = rgb(0x9a9a9a)
    override val slotFill: Int
    override val slotMuted: Int

    init {
        val slot = center(manager, SLOT)
        slotFill = averageColor(slot)
        slotMuted = rgb(if (averageLuminance(slot) < DARK_LIST) 0xd8d8d8 else 0x404040)
    }

    override fun background(g: GuiGraphicsExtractor, x: Int, y: Int) = draw(g, PANEL, x, y, 396, 220)

    override fun listPanel(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int) = draw(g, LIST, x, y, w, h)

    override fun tab(g: GuiGraphicsExtractor, x: Int, y: Int, active: Boolean) {
        // Breiter als der sichtbare Teil: Der rechte Rand verschwindet unter dem Buch.
        draw(g, PANEL, x - 3, y - 1, 36, 28)
        if (!active) g.fill(x - 1, y + 1, x + 25, y + 25, 0x40000000)
    }

    override fun slot(g: GuiGraphicsExtractor, x: Int, y: Int, highlighted: Boolean) {
        draw(g, SLOT, x, y, 18, 18)
        if (highlighted) g.fill(x + 1, y + 1, x + 17, y + 17, 0x80ffffff.toInt())
    }

    override fun selection(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, onList: Boolean) {
        val light = (if (onList) list else page).shadow
        g.fill(x, y, x + w, y + h, if (light) 0x28ffffff else 0x60ffffff)
        g.outline(x, y, w, h, if (light) -1 else rgb(0x303030))
    }

    override fun button(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, style: ButtonStyle, state: ButtonState) = draw(
        g,
        when (state) {
            ButtonState.NORMAL -> BUTTON
            ButtonState.HOVERED -> BUTTON_HOVERED
            ButtonState.DISABLED -> BUTTON_DISABLED
        },
        x, y, w, h,
    )

    override fun label(style: ButtonStyle, state: ButtonState) =
        Ink(rgb(if (state == ButtonState.DISABLED) 0xa0a0a0 else 0xffffff), shadow = true)

    override fun searchField(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int) = draw(g, FIELD, x - 2, y, w + 2, h)

    override fun scrollbar(g: GuiGraphicsExtractor, x: Int, y: Int, h: Int, thumbY: Int, thumbH: Int) {
        draw(g, SCROLL_TRACK, x, y, 6, h)
        draw(g, SCROLL_THUMB, x, thumbY, 6, thumbH)
    }

    private fun draw(g: GuiGraphicsExtractor, sprite: Identifier, x: Int, y: Int, w: Int, h: Int) =
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h)

    companion object {
        private const val DARK_PANEL = 125.0
        private const val DARK_LIST = 150.0

        private val PANEL = Identifier.withDefaultNamespace("popup/background")
        private val LIST = Identifier.withDefaultNamespace("recipe_book/overlay_recipe")
        private val SLOT = Identifier.withDefaultNamespace("container/slot")
        private val BUTTON = Identifier.withDefaultNamespace("widget/button")
        private val BUTTON_HOVERED = Identifier.withDefaultNamespace("widget/button_highlighted")
        private val BUTTON_DISABLED = Identifier.withDefaultNamespace("widget/button_disabled")
        private val FIELD = Identifier.withDefaultNamespace("widget/text_field")
        private val SCROLL_THUMB = Identifier.withDefaultNamespace("widget/scroller")
        private val SCROLL_TRACK = Identifier.withDefaultNamespace("widget/scroller_background")

        /** Texturdateien aller genutzten Sprites. */
        val TEXTURES = listOf(PANEL, LIST, SLOT, BUTTON, BUTTON_HOVERED, BUTTON_DISABLED, FIELD, SCROLL_THUMB, SCROLL_TRACK).map(::texture)

        private fun texture(sprite: Identifier) = sprite.withPath { "textures/gui/sprites/$it.png" }

        private fun colors(dark: Boolean) = if (dark) {
            SkinColors(-1, rgb(0xf4f4f4), rgb(0xc0c0c0), -1, 0x50ffffff, shadow = true)
        } else {
            SkinColors(rgb(0x303030), rgb(0x303030), rgb(0x5a5a5a), rgb(0x303030), 0x40000000, shadow = false)
        }

        /** Pixel der Bildmitte ohne den Rahmen, den die Metadaten des Packs nennen. */
        private fun center(manager: ResourceManager, sprite: Identifier): IntArray {
            val resource = manager.getResourceOrThrow(texture(sprite))
            val scaling = resource.metadata().getSection(GuiMetadataSection.TYPE).map { it.scaling() }.orElse(null)
            return resource.open().use(NativeImage::read).use { image ->
                var left = image.width / 8
                var top = image.height / 8
                var right = left
                var bottom = top
                if (scaling is GuiSpriteScaling.NineSlice) {
                    val factor = image.width.toDouble() / scaling.width()
                    left = (scaling.border().left() * factor).toInt()
                    top = (scaling.border().top() * factor).toInt()
                    right = (scaling.border().right() * factor).toInt()
                    bottom = (scaling.border().bottom() * factor).toInt()
                }
                val pixels = ArrayList<Int>()
                for (y in top until image.height - bottom) for (x in left until image.width - right) pixels += image.getPixel(x, y)
                pixels.toIntArray()
            }
        }
    }
}
