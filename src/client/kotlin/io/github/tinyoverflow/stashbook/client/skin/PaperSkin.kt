package io.github.tinyoverflow.stashbook.client.skin

import io.github.tinyoverflow.stashbook.client.StashbookClient
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines

/** Buch mit eigenen Texturen aus tools/GenerateTextures.java. Variante "light" oder "dark". */
class PaperSkin(variant: String) : BookSkin {
    private val dark = variant == "dark"
    private val book = StashbookClient.id("textures/gui/book/$variant.png")
    private val sprites = listOf(
        "tab", "tab_active", "slot", "slot_highlighted", "selection", "button", "button_hovered",
        "button_primary", "button_primary_hovered", "field", "scroll_track", "scroll_thumb",
    ).associateWith { StashbookClient.id("book/$variant/$it") }

    override val page = if (dark) {
        SkinColors(rgb(0xe59a68), rgb(0xeadfc9), rgb(0xab9a82), rgb(0xe8b36a), rgb(0x54463b), shadow = false)
    } else {
        SkinColors(rgb(0x8c3b20), rgb(0x3b2714), rgb(0x80633d), rgb(0x8c3b20), rgb(0xc4a873), shadow = false)
    }
    override val list = page
    override val field = Ink(page.text, shadow = false)
    override val fieldHint = page.muted
    override val slotFill = rgb(if (dark) 0x211b18 else 0xdcc798)
    override val slotMuted = page.muted
    private val primaryLabel = Ink(rgb(if (dark) 0xfff0dc else 0xfff3d6), shadow = false)

    override fun background(g: GuiGraphicsExtractor, x: Int, y: Int) =
        g.blit(RenderPipelines.GUI_TEXTURED, book, x, y, 0f, 0f, 396, 220, 512, 256)

    /** Die Liste steht direkt auf dem Papier. */
    override fun listPanel(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int) = Unit

    override fun tab(g: GuiGraphicsExtractor, x: Int, y: Int, active: Boolean) =
        draw(g, if (active) "tab_active" else "tab", x - 1, y - 1, 18, 24)

    override fun slot(g: GuiGraphicsExtractor, x: Int, y: Int, highlighted: Boolean) =
        draw(g, if (highlighted) "slot_highlighted" else "slot", x, y, 18, 18)

    override fun selection(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, onList: Boolean) =
        draw(g, "selection", x, y, w, h)

    override fun button(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, style: ButtonStyle, state: ButtonState) {
        val base = if (style == ButtonStyle.PRIMARY && state != ButtonState.DISABLED) "button_primary" else "button"
        draw(g, if (state == ButtonState.HOVERED) base + "_hovered" else base, x, y, w, h)
    }

    override fun label(style: ButtonStyle, state: ButtonState): Ink = when {
        state == ButtonState.DISABLED -> Ink(page.muted, shadow = false)
        style == ButtonStyle.PRIMARY -> primaryLabel
        else -> Ink(page.text, shadow = false)
    }

    override fun searchField(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int) = draw(g, "field", x, y, w, h)

    override fun scrollbar(g: GuiGraphicsExtractor, x: Int, y: Int, h: Int, thumbY: Int, thumbH: Int) {
        draw(g, "scroll_track", x, y, 5, h)
        draw(g, "scroll_thumb", x, thumbY, 5, thumbH)
    }

    private fun draw(g: GuiGraphicsExtractor, name: String, x: Int, y: Int, w: Int, h: Int) =
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprites.getValue(name), x, y, w, h)
}

internal fun rgb(color: Int): Int = color or (0xff shl 24)
