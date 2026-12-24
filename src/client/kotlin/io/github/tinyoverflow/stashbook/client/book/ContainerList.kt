package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.HitGroup
import io.github.tinyoverflow.stashbook.core.fitText
import net.minecraft.network.chat.Component

/** Behälter unter Überschriften je Welt, einer ist ausgewählt. [onPanel] steht für die Liste auf der rechten Seite. */
class ContainerList(private val labels: Labels, view: Area, barX: Int, private val onPanel: Boolean) {
    /** Zwei Zeilen Text und die Zahl rechts. [tooltip] folgt auf Name und Ort. */
    class Texts(val count: String, val details: String, val tooltip: List<String>)

    private class Row(val y: Int, val height: Int, val title: String, val hit: Hit?)

    val scroll = ScrollArea(view, barX)
    var groups: List<HitGroup> = emptyList()
        private set
    var selected: Hit? = null
        private set
    private var rows: List<Row> = emptyList()
    val titles get() = rows.filter { it.hit == null }.map { it.title }

    /** Zeigt [groups] und wählt den Behälter [keep] oder den ersten. */
    fun show(groups: List<HitGroup>, keep: String? = null) {
        val hits = groups.flatMap { it.hits }
        this.groups = groups
        rows = buildRows()
        selected = hits.firstOrNull { it.container.id == keep } ?: hits.firstOrNull()
        if (keep == null || selected?.container?.id != keep) scroll.reset()
        scroll.content = rows.lastOrNull()?.let { it.y + it.height } ?: 0
    }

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

    fun draw(pen: Pen, texts: (Hit) -> Texts) {
        pen.clip(scroll.view) { rows.forEach { drawRow(pen, it, texts) } }
        scroll.draw(pen)
    }

    private fun drawRow(pen: Pen, row: Row, texts: (Hit) -> Texts) {
        val view = scroll.view
        val y = view.y + 1 + row.y - scroll.offset
        if (y + row.height <= view.y || y >= view.y + view.h) return
        val x = view.x
        val w = view.w - if (scroll.scrolls) 9 else 0
        val colors = if (onPanel) pen.skin.list else pen.skin.page
        val hit = row.hit
        if (hit == null) {
            pen.text(fitText(row.title, w - 4, pen.measure), x + 2, y + 1, colors.heading, colors.shadow)
            pen.line(x + 2, y + 11, w - 4, colors.line)
            return
        }
        if (hit == selected) pen.skin.selection(pen.g, x, y, w, ROW, onList = onPanel)
        val container = hit.container
        val text = texts(hit)
        val name = labels.name(container)
        pen.g.fakeItem(labels.icon(container.kind), x + 3, y + 3)
        pen.text(fitText(name, w - 31 - pen.font.width(text.count), pen.measure), x + 23, y + 3, colors.text, colors.shadow)
        pen.textRight(text.count, x + w - 4, y + 3, colors.number, colors.shadow)
        pen.text(fitText(text.details, w - 27, pen.measure), x + 23, y + 12, colors.muted, colors.shadow)
        if (pen.hovers(view) && pen.hovers(Area(x, y, w, ROW))) {
            val where = listOfNotNull(labels.kind(container.kind), labels.coordinates(hit)).joinToString(" · ")
            pen.tooltip = (listOf(name, where) + text.tooltip)
                .mapIndexed { i, line -> Component.literal(line).withColor(if (i == 0) 0xffffff else 0xaaaaaa) }
        }
    }

    /** Wählt die getroffene Zeile aus und gibt sie zurück. */
    fun click(x: Double, y: Double): Hit? {
        if (!scroll.view.contains(x, y)) return null
        val at = (y - scroll.view.y - 1 + scroll.offset).toInt()
        val hit = rows.firstOrNull { at >= it.y && at < it.y + it.height }?.hit ?: return null
        selected = hit
        return hit
    }

    private companion object {
        const val ROW = 22
    }
}
