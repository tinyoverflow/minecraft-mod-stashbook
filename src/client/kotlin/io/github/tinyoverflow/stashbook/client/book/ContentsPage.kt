package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.ButtonStyle
import io.github.tinyoverflow.bookbinder.api.Pen
import io.github.tinyoverflow.bookbinder.api.TextLayout
import io.github.tinyoverflow.stashbook.client.Marker
import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.ItemKey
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

    /** Der zweite Klick auf „Aus dem Buch entfernen“ gilt. */
    var removeConfirmed = false
        private set
    private var removeAsked = false
    private val subtitle = listOfNotNull(labels.kind(container.kind), labels.place(hit)).joinToString(" · ")

    fun draw(pen: Pen) {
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

        for (slot in 0 until container.size) drawSlot(pen, slot)

        val info = if (removeAsked) TextLayout.wrap(labels.tr("stashbook.action.remove.hint"), 172, pen::measure, 2)
        else listOf(labels.seenExactly(container.lastSeen), labels.filled(container))
        info.forEachIndexed { i, line -> pen.text(line, 208, 149 + i * 10, colors.muted, colors.shadow) }
        val remove = if (removeAsked) "stashbook.action.remove.confirm" else "stashbook.action.remove"
        pen.button(REMOVE_BUTTON, labels.tr(remove), if (removeAsked) ButtonStyle.PRIMARY else ButtonStyle.NORMAL, true)
        val mark = if (container.id == Marker.marked) "stashbook.action.unmark_world" else "stashbook.action.mark_world"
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

    private fun drawSlot(pen: Pen, slot: Int) {
        val x = 213 + slot % 9 * 18
        val y = 36 + slot / 9 * 18
        val entry = slots[slot]
        val match = entry != null && wanted != null && (entry.item == wanted || entry.packed(wanted) > 0)
        pen.skin.slot(pen.graphics, x, y, match)
        if (entry == null) return
        val stack = stacks.getValue(slot)
        pen.graphics.fakeItem(stack, x + 1, y + 1)
        val count = if (entry.count > 1) entry.count.toString() else ""
        if (match || wanted == null) {
            pen.graphics.itemDecorations(pen.font, stack, x + 1, y + 1, count)
        } else {
            // Nicht gesuchte Items treten auf 30 % zurück, ihre Menge bleibt lesbar.
            pen.graphics.fill(x + 1, y + 1, x + 17, y + 17, (pen.skin.slotFill and 0xffffff) or (0xb3 shl 24))
            pen.textRight(count, x + 17, y + 10, pen.skin.slotMuted)
        }
        if (pen.hovers(Area(x, y, 18, 18))) {
            pen.tooltip = labels.tooltip(stack, entry.item)
        }
    }

    companion object {
        val REMOVE_BUTTON = Area(206, 171, 176, 17)
        val MARK_BUTTON = Area(206, 190, 176, 17)
    }
}
