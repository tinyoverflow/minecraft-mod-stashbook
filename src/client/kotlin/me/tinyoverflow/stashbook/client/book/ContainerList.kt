package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.BookGround
import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.ScrollArea
import me.tinyoverflow.bookbinder.api.SkinColors
import me.tinyoverflow.bookbinder.api.TextLayout
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.HitGroup
import net.minecraft.network.chat.Component

/** Behälter unter Überschriften je Welt, einer ist ausgewählt. [onPanel] steht für die Liste auf der rechten Seite. */
class ContainerList(private val labels: Labels, view: Area, barX: Int, private val onPanel: Boolean) {
    /** Überschrift oder Behälter. [here] heißt: In dieser Welt ist der Spieler. */
    private class Row(val y: Int, val height: Int, val title: String, val here: Boolean, val hit: Hit?)

    val scroll = ScrollArea(view, barX).setGround(if (onPanel) BookGround.LIST else BookGround.PAGE)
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
            add(Row(y, 14, labels.title(group), group is HitGroup.Current, null))
            y += 14
            for (hit in group.hits) {
                add(Row(y, ROW, "", false, hit))
                y += ROW
            }
        }
    }

    fun draw(pen: Pen, texts: (Hit) -> RowTexts) {
        pen.clip(scroll.view) { rows.forEach { drawRow(pen, it, texts) } }
        scroll.draw(pen)
    }

    private fun drawRow(pen: Pen, row: Row, texts: (Hit) -> RowTexts) {
        val view = scroll.view
        val y = view.y + 1 + row.y - scroll.offset
        if (y + row.height <= view.y || y >= view.y + view.h) return
        val x = view.x
        val w = view.w - if (scroll.canScroll()) 9 else 0
        val colors = if (onPanel) pen.skin.list else pen.skin.page
        val hit = row.hit
        if (hit == null) {
            pen.text(TextLayout.fit(row.title, w - 8 - PLAYER_WIDTH, pen::measure), x + 2, y + 1, colors.heading, colors.shadow)
            pen.line(x + 2, y + 11, w - 4, colors.line)
            if (row.here) pen.player(x + w - 4, y + 11, labels.tr("stashbook.world.here"))
            return
        }
        if (hit == selected) pen.skin.selection(pen.graphics, x, y, w, ROW, onPanel)
        pen.containerRow(labels, hit, Area(x, y, w, ROW), colors, texts(hit), clip = view)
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

/** Zwei Zeilen Text und die Zahl rechts. [tooltip] folgt auf Name und Ort. */
class RowTexts(val count: String, val details: String, val tooltip: List<String>)

/** Ein Behälter mit Symbol, Name und Ort. Außerhalb von [clip] gibt es keinen Tooltip. */
internal fun Pen.containerRow(labels: Labels, hit: Hit, area: Area, colors: SkinColors, text: RowTexts, clip: Area = area) {
    val container = hit.container
    val name = labels.name(container)
    val x = area.x
    val y = area.y
    val w = area.w
    graphics.fakeItem(labels.icon(container.kind), x + 3, y + 3)
    text(TextLayout.fit(name, w - 31 - font.width(text.count), ::measure), x + 23, y + 3, colors.text, colors.shadow)
    textRight(text.count, x + w - 4, y + 3, colors.number, colors.shadow)
    text(TextLayout.fit(text.details, w - 27, ::measure), x + 23, y + 12, colors.muted, colors.shadow)
    if (hovers(clip) && hovers(area)) {
        val where = listOfNotNull(labels.kind(container.kind), labels.coordinates(hit)).joinToString(" · ")
        tooltip = (listOf(name, where) + text.tooltip)
            .mapIndexed { i, line -> Component.literal(line).withColor(if (i == 0) 0xffffff else 0xaaaaaa) }
    }
}
