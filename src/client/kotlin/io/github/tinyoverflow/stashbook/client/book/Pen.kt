package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.client.StashbookClient
import io.github.tinyoverflow.stashbook.client.skin.BookSkin
import io.github.tinyoverflow.stashbook.client.skin.ButtonState
import io.github.tinyoverflow.stashbook.client.skin.ButtonStyle
import io.github.tinyoverflow.stashbook.core.fitText
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component

/** Zeichenhilfe für ein Bild. Alle Maße und die Maus sind in Buchkoordinaten. */
class Pen(val g: GuiGraphicsExtractor, val font: Font, val skin: BookSkin, val mouseX: Double, val mouseY: Double) {
    /** Wird nach dem Buch in Bildschirmkoordinaten gezeichnet. */
    var tooltip: List<Component>? = null

    val measure: (String) -> Int = { font.width(it) }

    fun text(text: String, x: Int, y: Int, color: Int, shadow: Boolean = false) = g.text(font, text, x, y, color, shadow)

    fun textRight(text: String, x: Int, y: Int, color: Int, shadow: Boolean = false) =
        text(text, x - font.width(text) + 1, y, color, shadow)

    fun textCenter(text: String, x: Int, y: Int, color: Int, shadow: Boolean = false) =
        text(text, x - font.width(text) / 2, y, color, shadow)

    fun line(x: Int, y: Int, w: Int, color: Int) = g.fill(x, y, x + w, y + 1, color)

    /** Punktlinie zwischen Name und Zahl, wie in einem Inhaltsverzeichnis. */
    fun leader(from: Int, to: Int, y: Int) {
        for (x in to downTo from step 3) g.fill(x, y, x + 1, y + 1, skin.page.line)
    }

    /** Kleine Spielfigur mit den Füßen auf [bottom], steht für „hier bist du“. */
    fun player(right: Int, bottom: Int, tooltip: String) {
        val area = Area(right - PLAYER_WIDTH, bottom - PLAYER_HEIGHT, PLAYER_WIDTH, PLAYER_HEIGHT)
        g.blitSprite(RenderPipelines.GUI_TEXTURED, PLAYER, area.x, area.y, area.w, area.h)
        if (hovers(area)) this.tooltip = listOf(Component.literal(tooltip))
    }

    fun hovers(area: Area) = area.contains(mouseX, mouseY)

    fun button(area: Area, label: String, style: ButtonStyle = ButtonStyle.NORMAL, enabled: Boolean = true) {
        val state = if (!enabled) ButtonState.DISABLED else if (hovers(area)) ButtonState.HOVERED else ButtonState.NORMAL
        skin.button(g, area.x, area.y, area.w, area.h, style, state)
        val ink = skin.label(style, state)
        textCenter(fitText(label, area.w - 6, measure), area.x + area.w / 2, area.y + (area.h - 7) / 2, ink.color, ink.shadow)
    }

    inline fun clip(area: Area, draw: () -> Unit) {
        g.enableScissor(area.x, area.y, area.x + area.w, area.y + area.h)
        draw()
        g.disableScissor()
    }

    companion object {
        const val PLAYER_WIDTH = 6
        private const val PLAYER_HEIGHT = 11
        private val PLAYER = StashbookClient.id("player")
    }
}
