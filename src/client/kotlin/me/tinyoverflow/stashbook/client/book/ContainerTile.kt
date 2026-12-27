package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.BookColor
import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.TextLayout
import me.tinyoverflow.bookbinder.api.widget.BookWidget
import me.tinyoverflow.bookbinder.api.xml.Attribute
import me.tinyoverflow.bookbinder.api.xml.Element
import me.tinyoverflow.bookbinder.api.xml.Elements
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.StorageKind
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component

/**
 * Ein Behälter in einer Liste: Symbol, Name, Menge und Ort, dazu das Fähnchen, das ihn in der Welt markiert.
 * In den XML-Dateien heißt er `<my:container_row/>`. [whole]: Ein Klick irgendwo in der Zeile markiert, sonst nur einer auf das Fähnchen.
 */
class ContainerTile(private val row: ContainerRow, private val whole: Boolean) : BookWidget(Area(0, 0, 0, HEIGHT)) {
    private val flag get() = Area(area.x + area.w - 10, area.y + 9, 10, 10)

    override fun getMinWidth(): Int = 60

    override fun draw(pen: Pen, delta: Float) {
        val colors = pen.colors
        val pointed = row.canMark && pen.hovers(if (whole) area else flag)
        val alpha = if (row.marked) 0xff else if (pointed) PALE else 0
        val left = area.x + 20
        val right = area.x + area.w

        if (alpha > 0) pen.graphics.blitSprite(
            RenderPipelines.GUI_TEXTURED, if (row.hit.container.kind in ROUNDED) CHEST else BLOCK, area.x - 1, area.y, 18, 18, pen.skin.getColor(CLOTH) alpha alpha,
        )
        pen.graphics.fakeItem(row.icon, area.x, area.y + 1)
        pen.textRight(row.count, right, area.y + 1, colors.number, colors.shadow)
        pen.text(TextLayout.fit(row.name, right - pen.measure(row.count) - 4 - left, pen::measure), left, area.y + 1, colors.text, colors.shadow)
        pen.text(TextLayout.fit(row.details, right - 11 - left, pen::measure), left, area.y + 10, colors.muted, colors.shadow)
        if (alpha > 0) for ((y, line) in FLAG.withIndex()) for ((x, dot) in line.withIndex()) {
            val color = when (dot) {
                'p' -> colors.muted
                'r' -> pen.skin.getColor(CLOTH)
                'd' -> pen.skin.getColor(SHADE)
                else -> continue
            }
            pen.graphics.fill(right - 8 + x, area.y + 10 + y, right - 7 + x, area.y + 11 + y, color alpha alpha)
        }
        if (pointed) {
            val hint = Component.translatable(if (row.marked) "stashbook.action.unmark.world" else "stashbook.action.mark.world")
            pen.tooltip = if (whole) row.tooltip + hint.withColor(0xf5d483) else listOf(hint)
        }
    }

    override fun click(x: Double, y: Double, doubleClick: Boolean): Boolean {
        if (!row.canMark || !whole && !flag.contains(x, y)) return false
        row.toggleMark()
        return true
    }

    companion object {
        private const val HEIGHT = 18
        private const val PALE = 0x66
        private val CLOTH = BookColor.of(0xb4513a, 0xd9764f)
        private val SHADE = BookColor.of(0x8c3b20, 0xa9532f)
        private val FLAG = listOf("p.......", "prrr....", "prrrrrrr", "prrrrrr.", "prrrddd.", "pddd.ddd", "p.......", "p.......")
        private val CHEST = StashbookClient.id("marked/chest")
        private val BLOCK = StashbookClient.id("marked/block")
        private val ROUNDED = setOf(StorageKind.CHEST, StorageKind.LARGE_CHEST, StorageKind.ENDER_CHEST)

        private infix fun Int.alpha(alpha: Int): Int = this and 0xffffff or (alpha shl 24)

        fun register() = Elements.register(
            StashbookClient.id("container_row"),
            Element.widget("A container with its name, amount and place, and a flag that marks it in the world.") {
                ContainerTile(it.value("Container").get() as ContainerRow, whole = false)
            }.with(Attribute.value("Container", "A ContainerRow.").required()),
        )
    }
}
