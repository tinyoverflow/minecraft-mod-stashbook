package me.tinyoverflow.stashbook.client

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.BookIcon
import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.TextLayout
import me.tinyoverflow.stashbook.client.book.Labels
import me.tinyoverflow.stashbook.core.Label
import net.minecraft.client.Minecraft
import net.minecraft.world.item.ItemStack

/**
 * Das Menü neben einem angeklickten Item: nur dieses oder gleich seine ganze Gruppe. Jede Zeile zeigt ein paar Beispiele, unter der Maus
 * wechseln sie durch. [x] und [y] liegen relativ zur Kiste, damit das Menü bei einer neuen Fenstergröße mitkommt.
 */
class LabelMenu internal constructor(val picked: ItemStack, private val x: Int, private val y: Int) {
    private class Row(val label: Label, val name: String, val examples: List<ItemStack>)

    val options: List<Label>
    private val item = ItemTraits.key(picked)
    private var rows: List<Row>? = null
    private var hovered = -1
    private var hoveredSince = 0L

    var area = Area(0, 0, 0, 0)
        private set

    /** Die Zeilen in der Reihenfolge von [options]. */
    var spots: List<Area> = emptyList()
        private set

    init {
        val registries = Minecraft.getInstance().level?.registryAccess()
        val example = if (item.variant.isEmpty() || registries == null) null else ItemData.encode(picked, registries)
        options = listOf(Label.Single(item, example)) + ItemGroups.of(item).map { Label.Group(it) }
    }

    fun labelAt(x: Double, y: Double): Label? = spots.indexOfFirst { it.contains(x, y) }.let(options::getOrNull)

    private fun rows(labels: Labels) = rows ?: options.map {
        when (it) {
            is Label.Single -> Row(it, labels.tr("stashbook.label.only"), listOf(picked))
            is Label.Group -> Row(it, labels.label(it), ItemGroups.items(it.id).filter { stack -> ItemTraits.key(stack) != item })
        }
    }.also { rows = it }

    fun draw(pen: Pen, labels: Labels, chosen: List<Label>, left: Int, top: Int, width: Int, height: Int) {
        val rows = rows(labels)
        val colors = pen.skin.page
        val w = (rows.maxOf { pen.measure(it.name) } + TEXT + GAP + EXAMPLES * ITEM + EDGE + 2).coerceAtMost(width - 2 * MARGIN)
        val rowHeight = ((height - 2 * MARGIN - 2 * EDGE) / rows.size).coerceAtMost(ROW)
        val h = rows.size * rowHeight + 2 * EDGE
        val right = left + x + ITEM + 2
        val menuX = if (right + w <= width - MARGIN) right else (left + x - 4 - w).coerceAtLeast(MARGIN)
        area = Area(menuX, (top + y + ITEM - h).coerceIn(MARGIN, maxOf(MARGIN, height - MARGIN - h)), w, h)
        spots = rows.indices.map { Area(area.x + EDGE, area.y + EDGE + it * rowHeight, w - 2 * EDGE, rowHeight) }

        pen.skin.note(pen.graphics, area.x, area.y, w, h, 1)
        val now = System.currentTimeMillis()
        val pointed = spots.indexOfFirst(pen::hovers)
        if (pointed != hovered) {
            hovered = pointed
            hoveredSince = now
        }
        for ((index, row) in rows.withIndex()) {
            val spot = spots[index]
            if (index == hovered) pen.skin.selection(pen.graphics, spot.x, spot.y, spot.w, spot.h, false)
            val assigned = chosen.any(row.label::isSame)
            val textY = spot.y + (spot.h - 7) / 2
            val textX = area.x + TEXT
            val itemsX = area.x + w - EDGE - 2 - EXAMPLES * ITEM
            val name = TextLayout.fit(row.name, itemsX - GAP - textX - if (assigned) 11 else 0, pen::measure)
            pen.text(name, textX, textY, if (assigned) colors.muted else colors.text, colors.shadow)
            if (assigned) pen.icon(BookIcon.CHECK, textX + pen.measure(name) + 3, textY + 1, pen.skin.yes)
            val shown = row.examples.size.coerceAtMost(EXAMPLES)
            val turn = if (index == hovered && row.examples.size > EXAMPLES) ((now - hoveredSince) / TURN_MILLIS).toInt() else 0
            repeat(shown) {
                pen.graphics.fakeItem(row.examples[(turn + it) % row.examples.size], itemsX + (EXAMPLES - shown + it) * ITEM + 1, spot.y + (spot.h - 16) / 2)
            }
        }
    }

    private companion object {
        const val EXAMPLES = 3
        const val TURN_MILLIS = 600L
        const val MARGIN = 4
        const val EDGE = 3
        const val TEXT = 8
        const val GAP = 8
        const val ITEM = 18
        const val ROW = 19
    }
}
