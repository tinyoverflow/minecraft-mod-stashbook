package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.client.skin.ButtonStyle
import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.fitText
import net.minecraft.world.item.ItemStack

/** Rechte Seite mit allen Plätzen eines Behälters, wie sie beim letzten Öffnen aussahen. */
class ContentsPage(private val labels: Labels, hit: Hit, private val wanted: ItemKey) {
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
        pen.button(BookScreen.BACK_BUTTON, "<")
        pen.g.fakeItem(labels.icon(container.kind), 226, 10)
        pen.text(fitText(labels.name(container), 136, pen.measure), 246, 10, colors.text, colors.shadow)
        pen.text(fitText(subtitle, 136, pen.measure), 246, 20, colors.muted, colors.shadow)
        pen.line(206, 31, 176, colors.line)

        for (slot in 0 until container.size) drawSlot(pen, slot)

        pen.text(labels.seenExactly(container.lastSeen), 208, 149, colors.muted, colors.shadow)
        pen.text(labels.tr("stashbook.contents.filled", container.slots.size, container.size), 208, 159, colors.muted, colors.shadow)
        val remove = if (removeAsked) "stashbook.action.remove.confirm" else "stashbook.action.remove"
        pen.button(REMOVE_BUTTON, labels.tr(remove), if (removeAsked) ButtonStyle.PRIMARY else ButtonStyle.NORMAL)
        pen.laterButton(Area(206, 190, 176, 17), labels.tr("stashbook.action.mark_world"), ButtonStyle.PRIMARY)
    }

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
        val match = entry != null && (entry.item == wanted || entry.packed(wanted) > 0)
        pen.skin.slot(pen.g, x, y, highlighted = match)
        if (entry == null) return
        val stack = stacks.getValue(slot)
        pen.g.fakeItem(stack, x + 1, y + 1)
        val count = if (entry.count > 1) entry.count.toString() else ""
        if (match) {
            pen.g.itemDecorations(pen.font, stack, x + 1, y + 1, count)
        } else {
            // Nicht gesuchte Items treten auf 30 % zurück, ihre Menge bleibt lesbar.
            pen.g.fill(x + 1, y + 1, x + 17, y + 17, (pen.skin.slotFill and 0xffffff) or (0xb3 shl 24))
            pen.textRight(count, x + 17, y + 10, pen.skin.slotMuted)
        }
        if (pen.hovers(Area(x, y, 18, 18))) {
            pen.tooltip = labels.tooltip(stack, entry.item)
        }
    }

    companion object {
        val REMOVE_BUTTON = Area(206, 171, 176, 17)
    }
}
