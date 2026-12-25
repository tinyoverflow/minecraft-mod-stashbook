package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.ButtonStyle
import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.TextLayout
import me.tinyoverflow.bookbinder.api.widget.ItemGrid
import me.tinyoverflow.stashbook.client.Marker
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.ItemKey
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

/**
 * Rechte Seite mit allen Plätzen eines Behälters, wie sie beim letzten Öffnen aussahen.
 * [wanted] ist hervorgehoben, ohne sind alle Plätze gleich. [back] zeigt den Pfeil zurück.
 */
class ContentsPage(private val labels: Labels, val hit: Hit, private val wanted: ItemKey?, private val back: Boolean) {
    val container = hit.container
    private val slots = container.slots.associateBy { it.slot }
    private val stacks = slots.mapValues { labels.stack(it.value) }
    private val grid = ItemGrid(GRID) {}.apply { setItems((0 until container.size).map(::slot)) }

    /** Der zweite Klick auf „Aus dem Buch entfernen“ gilt. */
    var removeConfirmed = false
        private set
    private var removeAsked = false
    private val subtitle = listOfNotNull(labels.kind(container.kind), labels.place(hit)).joinToString(" · ")

    fun draw(pen: Pen, delta: Float) {
        val colors = pen.skin.page
        if (back) pen.button(BookScreen.BACK_BUTTON, "<")
        val x = if (back) 226 else 207
        val name = labels.name(container)
        val shown = TextLayout.fit(name, 362 - x, pen::measure)
        pen.graphics.fakeItem(labels.icon(container.kind), x, 10)
        pen.text(shown, x + 20, 10, colors.text, colors.shadow)
        pen.text(TextLayout.fit(subtitle, 362 - x, pen::measure), x + 20, 20, colors.muted, colors.shadow)
        if (shown != name && pen.hovers(Area(x, 9, 382 - x, 20))) pen.tooltip = listOf(Component.literal(name))
        pen.line(206, 31, 176, colors.line)

        grid.draw(pen, delta)

        val info = if (removeAsked) TextLayout.wrap(labels.tr("stashbook.action.remove.hint"), 172, pen::measure, 2)
        else listOf(labels.seenExactly(container.lastSeen), labels.filled(container))
        info.forEachIndexed { i, line -> pen.text(line, 208, 163 + i * 10, colors.muted, colors.shadow) }
        val remove = if (removeAsked) "stashbook.action.remove.confirm" else "stashbook.action.remove"
        pen.button(REMOVE_BUTTON, labels.tr(remove), if (removeAsked) ButtonStyle.PRIMARY else ButtonStyle.NORMAL, true)
        val mark = if (container.id == Marker.marked) "stashbook.action.unmark" else "stashbook.action.mark"
        pen.button(MARK_BUTTON, labels.tr(mark), ButtonStyle.PRIMARY, hit.place != null)
    }

    fun clickBack(x: Double, y: Double) = back && BookScreen.BACK_BUTTON.contains(x, y)

    fun stack(slot: Int): ItemStack? = stacks[slot]

    /** Fragt beim ersten Klick nach. Ein Klick woandershin nimmt die Frage zurück. */
    fun clickRemove(x: Double, y: Double): Boolean {
        val hit = REMOVE_BUTTON.contains(x, y)
        removeConfirmed = hit && removeAsked
        removeAsked = hit
        return hit
    }

    private fun slot(slot: Int): ItemGrid.Slot {
        val entry = slots[slot] ?: return ItemGrid.Slot.of(ItemStack.EMPTY)
        val stack = stacks.getValue(slot)
        val match = wanted != null && (entry.item == wanted || entry.packed(wanted) > 0)
        return ItemGrid.Slot.of(stack)
            .withCount(if (entry.count > 1) entry.count.toString() else "")
            .withHighlight(match)
            .withFade(wanted != null && !match)
            .withTooltip(labels.tooltip(stack, entry.item))
    }

    companion object {
        val GRID = Area(206, 36, 176, 122)
        val REMOVE_BUTTON = BookScreen.CONTENTS_BUTTON
        val MARK_BUTTON = BookScreen.MARK_BUTTON
    }
}
