package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.ButtonStyle
import io.github.tinyoverflow.bookbinder.api.Pen
import io.github.tinyoverflow.bookbinder.api.TextLayout
import io.github.tinyoverflow.stashbook.client.Marker
import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.HitGroup
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.ItemTotal
import net.minecraft.network.chat.Component

/** Rechte Seite mit allen Fundorten eines Items. [back] zeigt den Pfeil zurück. */
class PlacesPage(private val labels: Labels, val total: ItemTotal, locate: (ItemKey) -> List<HitGroup>, private val back: Boolean) {
    private val list = ContainerList(labels, Area(206, 28, 176, 158), 377, onPanel = true)
    val groups get() = list.groups
    val hit get() = list.selected
    val scroll get() = list.scroll

    init {
        list.show(locate(total.item))
    }

    fun draw(pen: Pen) {
        val colors = pen.skin.page
        if (back) pen.button(BookScreen.BACK_BUTTON, "<")
        val x = if (back) 226 else 207
        pen.graphics.fakeItem(labels.stack(total.item), x, 10)
        val count = labels.count(total.count)
        val name = labels.name(total.item)
        val shown = TextLayout.fit(name, 359 - x - pen.font.width(count), pen::measure)
        pen.text(shown, x + 19, 14, colors.text, colors.shadow)
        if (shown != name && pen.hovers(Area(x, 9, 382 - x, 18))) pen.tooltip = listOf(Component.literal(name))
        pen.textRight(count, 382, 14, colors.number, colors.shadow)
        pen.skin.listPanel(pen.graphics, 202, 24, 184, 164)
        list.draw(pen) { hit ->
            // Für alle drei Angaben reicht die Zeile nicht, die Verpackung ist wichtiger als das Datum.
            val packaging = labels.packaging(hit, total.item)
            RowTexts(
                count = labels.count(hit.count),
                details = listOfNotNull(labels.place(hit), packaging ?: labels.seen(hit.container.lastSeen)).joinToString(" · "),
                tooltip = listOfNotNull(packaging?.let { labels.tr("stashbook.packed", it) }, labels.seenExactly(hit.container.lastSeen)),
            )
        }
        val hit = hit
        pen.button(BookScreen.CONTENTS_BUTTON, labels.tr("stashbook.action.contents"), ButtonStyle.NORMAL, hit != null)
        val mark = if (hit != null && hit.container.id == Marker.marked) "stashbook.action.unmark" else "stashbook.action.mark"
        pen.button(BookScreen.MARK_BUTTON, labels.tr(mark), ButtonStyle.PRIMARY, hit?.place != null)
    }

    fun clickBack(x: Double, y: Double) = back && BookScreen.BACK_BUTTON.contains(x, y)

    fun click(x: Double, y: Double): Hit? = list.click(x, y)
}
