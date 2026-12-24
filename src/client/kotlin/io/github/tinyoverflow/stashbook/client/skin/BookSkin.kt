package io.github.tinyoverflow.stashbook.client.skin

import net.minecraft.client.gui.GuiGraphicsExtractor

/** Schriftfarben einer Buchseite. [line] trennt Überschriften vom Inhalt. */
data class SkinColors(val heading: Int, val text: Int, val muted: Int, val number: Int, val line: Int, val shadow: Boolean)

data class Ink(val color: Int, val shadow: Boolean)

enum class ButtonStyle { NORMAL, PRIMARY }
enum class ButtonState { NORMAL, HOVERED, DISABLED }

/** Aussehen des Buchs. Anordnung und Verhalten sind in allen Designs gleich. */
interface BookSkin {
    val left: SkinColors
    val right: SkinColors
    val field: Ink
    val fieldHint: Int

    fun background(g: GuiGraphicsExtractor, x: Int, y: Int)
    fun tab(g: GuiGraphicsExtractor, x: Int, y: Int, active: Boolean)
    fun slot(g: GuiGraphicsExtractor, x: Int, y: Int, highlighted: Boolean)
    fun selection(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int)
    fun button(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, style: ButtonStyle, state: ButtonState)
    fun label(style: ButtonStyle, state: ButtonState): Ink
    fun searchField(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int)
    fun scrollbar(g: GuiGraphicsExtractor, x: Int, y: Int, h: Int, thumbY: Int, thumbH: Int)

    /** Füllfarbe eines Platzes, um nicht gesuchte Items abzublenden. */
    val slotFill: Int
}
