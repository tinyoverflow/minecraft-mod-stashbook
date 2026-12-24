package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.client.skin.ButtonStyle
import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.HitGroup
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.ItemTotal
import io.github.tinyoverflow.stashbook.core.fitText
import io.github.tinyoverflow.stashbook.core.wrapText
import net.minecraft.network.chat.Component

/** Links der Bestand als Raster oder Trefferliste, rechts die Fundorte des gewählten Items. */
class SearchPage(private val labels: Labels, all: List<ItemTotal>, private val locate: (ItemKey) -> List<HitGroup>) {
    var query = ""
        private set
    var results = all
        private set
    var selected: ItemTotal? = null
        private set
    var groups: List<HitGroup> = emptyList()
        private set
    var hit: Hit? = null
        private set

    private var rows: List<Row> = emptyList()

    val leftScroll = ScrollArea(Area(14, 48, 176, 146), barX = 185)
    val rightScroll = ScrollArea(Area(206, 28, 176, 158), barX = 377)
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
        leftScroll.content = if (isGrid) (results.size + COLUMNS - 1) / COLUMNS * SLOT else results.size * ROW
        select(results.firstOrNull())
    }

    private fun select(total: ItemTotal?) {
        selected = total
        groups = total?.let { locate(it.item) }.orEmpty()
        hit = groups.firstOrNull()?.hits?.firstOrNull()
        rows = buildRows()
        rightScroll.reset()
        rightScroll.content = rows.lastOrNull()?.let { it.y + it.height } ?: 0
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

    private fun drawGrid(pen: Pen) {
        results.forEachIndexed { i, total ->
            val x = leftScroll.view.x + i % COLUMNS * SLOT
            val y = leftScroll.view.y + i / COLUMNS * SLOT - leftScroll.offset
            if (y + SLOT <= leftScroll.view.y || y >= leftScroll.view.y + leftScroll.view.h) return@forEachIndexed
            pen.skin.slot(pen.g, x, y, highlighted = total == selected)
            pen.g.fakeItem(labels.stack(total.item), x + 1, y + 1)
            pen.slotCount(labels.shortCount(total.count), x, y)
            if (pen.hovers(leftScroll.view) && pen.hovers(Area(x, y, SLOT, SLOT))) {
                pen.tooltip = listOf(Component.literal(labels.name(total.item)), Component.literal(labels.count(total.count)))
            }
        }
    }

    private fun drawList(pen: Pen) {
        val colors = pen.skin.page
        val x = leftScroll.view.x
        val w = leftScroll.view.w - if (leftScroll.scrolls) 8 else 0
        results.forEachIndexed { i, total ->
            val y = leftScroll.view.y + i * ROW - leftScroll.offset
            if (y + ROW <= leftScroll.view.y || y >= leftScroll.view.y + leftScroll.view.h) return@forEachIndexed
            if (total == selected) pen.skin.selection(pen.g, x, y, w, ROW - 1, onList = false)
            pen.g.fakeItem(labels.stack(total.item), x + 3, y + 2)
            val count = labels.count(total.count)
            val name = labels.name(total.item)
            val lines = wrapText(name, w - 31 - pen.font.width(count), pen.measure)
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

    fun drawRight(pen: Pen) {
        val total = selected ?: return
        val colors = pen.skin.page
        pen.g.fakeItem(labels.stack(total.item), 207, 10)
        val count = labels.count(total.count)
        val name = labels.name(total.item)
        val shown = fitText(name, 152 - pen.font.width(count), pen.measure)
        pen.text(shown, 226, 14, colors.text, colors.shadow)
        if (shown != name && pen.hovers(Area(206, 9, 176, 18))) pen.tooltip = listOf(Component.literal(name))
        pen.textRight(count, 382, 14, colors.number, colors.shadow)
        pen.skin.listPanel(pen.g, 202, 24, 184, 164)
        pen.clip(rightScroll.view) { rows.forEach { drawRow(pen, it) } }
        rightScroll.draw(pen)
        pen.button(BookScreen.CONTENTS_BUTTON, labels.tr("stashbook.action.contents"), enabled = hit != null)
        pen.laterButton(BookScreen.MARK_BUTTON, labels.tr("stashbook.action.mark"), ButtonStyle.PRIMARY)
    }

    private fun drawRow(pen: Pen, row: Row) {
        val view = rightScroll.view
        val y = view.y + 1 + row.y - rightScroll.offset
        if (y + row.height <= view.y || y >= view.y + view.h) return
        val x = view.x
        val w = view.w - if (rightScroll.scrolls) 9 else 0
        val colors = pen.skin.list
        val hit = row.hit
        if (hit == null) {
            pen.text(row.title, x + 2, y + 1, colors.heading, colors.shadow)
            pen.line(x + 2, y + 11, w - 4, colors.line)
            return
        }
        if (hit == this.hit) pen.skin.selection(pen.g, x, y, w, ROW, onList = true)
        val container = hit.container
        val name = labels.name(container)
        val count = labels.count(hit.count)
        val shown = fitText(name, w - 31 - pen.font.width(count), pen.measure)
        pen.g.fakeItem(labels.icon(container.kind), x + 3, y + 3)
        pen.text(shown, x + 23, y + 3, colors.text, colors.shadow)
        pen.textRight(count, x + w - 4, y + 3, colors.number, colors.shadow)
        // Für alle drei Angaben reicht die Zeile nicht, die Verpackung ist wichtiger als das Datum.
        val packaging = selected?.let { labels.packaging(hit, it.item) }
        val details = listOfNotNull(labels.place(hit), packaging ?: labels.seen(container.lastSeen)).joinToString(" · ")
        pen.text(fitText(details, w - 27, pen.measure), x + 23, y + 12, colors.muted, colors.shadow)
        if (pen.hovers(view) && pen.hovers(Area(x, y, w, ROW))) {
            val where = listOfNotNull(labels.kind(container.kind), labels.coordinates(hit)).joinToString(" · ")
            pen.tooltip = listOfNotNull(name, where, packaging?.let { labels.tr("stashbook.packed", it) }, labels.seenExactly(container.lastSeen))
                .mapIndexed { i, line -> Component.literal(line).withColor(if (i == 0) 0xffffff else 0xaaaaaa) }
        }
    }

    fun clickLeft(x: Double, y: Double): Boolean {
        if (!leftScroll.view.contains(x, y)) return false
        val row = (y - leftScroll.view.y + leftScroll.offset).toInt()
        val index = if (isGrid) {
            val column = (x - leftScroll.view.x).toInt() / SLOT
            if (column >= COLUMNS) return false
            row / SLOT * COLUMNS + column
        } else {
            row / ROW
        }
        select(results.getOrNull(index) ?: return false)
        return true
    }

    fun clickRight(x: Double, y: Double): Boolean {
        if (!rightScroll.view.contains(x, y)) return false
        val at = (y - rightScroll.view.y - 1 + rightScroll.offset).toInt()
        hit = rows.firstOrNull { at >= it.y && at < it.y + it.height }?.hit ?: return false
        return true
    }

    private class Row(val y: Int, val height: Int, val title: String, val hit: Hit?)

    private fun buildRows(): List<Row> = buildList {
        var y = 0
        for (group in groups) {
            if (y > 0) y += 3
            add(Row(y, 14, labels.title(group), null))
            y += 14
            for (hit in group.hits) {
                add(Row(y, ROW, "", hit))
                y += ROW
            }
        }
    }

    private companion object {
        const val COLUMNS = 9
        const val SLOT = 18
        const val ROW = 22
    }
}
