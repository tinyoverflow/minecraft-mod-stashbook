package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.Pen
import io.github.tinyoverflow.bookbinder.api.ScrollArea
import io.github.tinyoverflow.bookbinder.api.TextLayout
import io.github.tinyoverflow.stashbook.core.HitGroup
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.ItemTotal
import net.minecraft.network.chat.Component

/** Links der Bestand als Raster oder Trefferliste, rechts die Fundorte des gewählten Items. */
class SearchPage(private val labels: Labels, all: List<ItemTotal>, private val locate: (ItemKey) -> List<HitGroup>) {
    var query = ""
        private set
    var results = all
        private set
    var selected: ItemTotal? = null
        private set
    var places: PlacesPage? = null
        private set

    val leftScroll = ScrollArea(Area(14, 48, 176, 146), 185)
    private val isGrid get() = query.isBlank()

    init {
        show(all)
    }

    fun search(text: String, matching: List<ItemTotal>) {
        query = text
        show(matching)
    }

    /** Neuer Bestand bei gleicher Suche. Die Auswahl bleibt, wenn es sie noch gibt. */
    fun refresh(matching: List<ItemTotal>) {
        val item = selected?.item
        show(matching)
        matching.firstOrNull { it.item == item }?.let(::select)
    }

    private fun show(matching: List<ItemTotal>) {
        results = matching
        leftScroll.reset()
        leftScroll.content = if (isGrid) (results.size + COLUMNS - 1) / COLUMNS * CELL_HEIGHT else results.size * ROW
        select(results.firstOrNull())
    }

    private fun select(total: ItemTotal?) {
        selected = total
        places = total?.let { PlacesPage(labels, it, locate, back = false) }
    }

    fun drawLeft(pen: Pen) {
        val colors = pen.skin.page
        if (results.isEmpty()) {
            pen.textCenter(labels.tr("stashbook.search.empty"), 102, 90, colors.muted, colors.shadow)
        } else {
            pen.clip(leftScroll.view) { if (isGrid) drawGrid(pen) else drawList(pen) }
            leftScroll.draw(pen)
        }
        val count = labels.counted("stashbook.items", results.size.toLong())
        pen.text(if (isGrid) labels.tr("stashbook.search.sorted", count) else count, 16, 199, colors.muted, colors.shadow)
    }

    /** Ohne Kästchen und mit der Menge unter dem Symbol, damit das Raster nicht wie ein Inventar drängt. */
    private fun drawGrid(pen: Pen) {
        val colors = pen.skin.page
        val view = leftScroll.view
        results.forEachIndexed { i, total ->
            val x = view.x + i % COLUMNS * CELL_WIDTH
            val y = view.y + i / COLUMNS * CELL_HEIGHT - leftScroll.offset
            if (y + CELL_HEIGHT <= view.y || y >= view.y + view.h) return@forEachIndexed
            val chosen = total == selected
            if (chosen) pen.skin.selection(pen.graphics, x, y, CELL_WIDTH - 1, CELL_HEIGHT - 1, false)
            pen.graphics.fakeItem(labels.stack(total.item), x + (CELL_WIDTH - 1 - 16) / 2, y + 2)
            pen.textCenter(labels.shortCount(total.count), x + CELL_WIDTH / 2, y + 19, if (chosen) colors.number else colors.muted, colors.shadow)
            if (pen.hovers(view) && pen.hovers(Area(x, y, CELL_WIDTH, CELL_HEIGHT))) {
                pen.tooltip = listOf(Component.literal(labels.name(total.item)), Component.literal(labels.count(total.count)))
            }
        }
    }

    private fun drawList(pen: Pen) {
        val colors = pen.skin.page
        val x = leftScroll.view.x
        val w = leftScroll.view.w - if (leftScroll.canScroll()) 8 else 0
        results.forEachIndexed { i, total ->
            val y = leftScroll.view.y + i * ROW - leftScroll.offset
            if (y + ROW <= leftScroll.view.y || y >= leftScroll.view.y + leftScroll.view.h) return@forEachIndexed
            if (total == selected) pen.skin.selection(pen.graphics, x, y, w, ROW - 1, false)
            pen.graphics.fakeItem(labels.stack(total.item), x + 3, y + 2)
            val count = labels.count(total.count)
            val name = labels.name(total.item)
            val lines = TextLayout.wrap(name, w - 31 - pen.font.width(count), pen::measure, 2)
            if (lines.size == 1) {
                pen.text(lines[0], x + 23, y + 7, colors.text, colors.shadow)
            } else {
                lines.forEachIndexed { n, line -> pen.text(line, x + 23, y + 2 + n * 9, colors.text, colors.shadow) }
            }
            pen.textRight(count, x + w - 4, y + 7, colors.number, colors.shadow)
            if (lines.last().endsWith('…') && pen.hovers(leftScroll.view) && pen.hovers(Area(x, y, w, ROW))) {
                pen.tooltip = listOf(Component.literal(name))
            }
        }
    }

    fun clickLeft(x: Double, y: Double): Boolean {
        if (!leftScroll.view.contains(x, y)) return false
        val row = (y - leftScroll.view.y + leftScroll.offset).toInt()
        val index = if (isGrid) {
            val column = (x - leftScroll.view.x).toInt() / CELL_WIDTH
            if (column >= COLUMNS) return false
            row / CELL_HEIGHT * COLUMNS + column
        } else {
            row / ROW
        }
        select(results.getOrNull(index) ?: return false)
        return true
    }

    private companion object {
        const val COLUMNS = 6
        const val CELL_WIDTH = 28
        const val CELL_HEIGHT = 29
        const val ROW = 22
    }
}
