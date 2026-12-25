package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.Pen
import io.github.tinyoverflow.bookbinder.api.ScrollArea
import io.github.tinyoverflow.bookbinder.api.TextLayout
import io.github.tinyoverflow.stashbook.client.ItemCategories
import io.github.tinyoverflow.stashbook.core.HitGroup
import io.github.tinyoverflow.stashbook.core.ItemGroup
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.ItemTotal
import io.github.tinyoverflow.stashbook.core.groupedBy
import net.minecraft.network.chat.Component
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Links die Gruppen des Kreativmenüs, rechts deren Gegenstände, beides nach Menge. */
class CategoriesPage(private val labels: Labels, private val locate: (ItemKey) -> List<HitGroup>) {
    val leftScroll = ScrollArea(Area(14, 30, 176, 162), 185)
    val rightScroll = ScrollArea(Area(206, 30, 176, 162), 377)
    var groups: List<ItemGroup<CreativeModeTab?>> = emptyList()
        private set
    var selected: ItemGroup<CreativeModeTab?>? = null
        private set

    /** Fundorte des rechts angeklickten Items. */
    var places: PlacesPage? = null
        private set

    /** Neuer Bestand. Gruppe und Item bleiben gewählt, wenn es sie noch gibt. */
    fun show(all: List<ItemTotal>) {
        val item = places?.total?.item
        groups = all.groupedBy(ItemCategories::of)
        leftScroll.content = groups.size * ROW
        val again = groups.firstOrNull { selected != null && it.key == selected?.key }
        select(again ?: groups.firstOrNull(), keepScroll = again != null)
        places = selected?.items?.firstOrNull { it.item == item }?.let(::placesOf)
    }

    private fun select(group: ItemGroup<CreativeModeTab?>?, keepScroll: Boolean = false) {
        selected = group
        places = null
        if (!keepScroll) rightScroll.reset()
        rightScroll.content = (group?.items?.size ?: 0) * ROW
    }

    private fun placesOf(total: ItemTotal) = PlacesPage(labels, total, locate, back = true)

    fun closePlaces() {
        places = null
    }

    fun name(group: ItemGroup<CreativeModeTab?>): String =
        group.key?.displayName?.string ?: labels.tr("stashbook.categories.other")

    fun drawLeft(pen: Pen) {
        val colors = pen.skin.page
        rows(pen, leftScroll, groups.size) { i, area ->
            val group = groups[i]
            if (group === selected) pen.skin.selection(pen.graphics, area.x, area.y, area.w, area.h, false)
            row(pen, area, group.key?.iconItem ?: OTHER, name(group), group.count)
        }
        val kinds = labels.counted("stashbook.items", groups.sumOf { it.items.size }.toLong())
        pen.text(labels.tr("stashbook.search.sorted", kinds), 16, 199, colors.muted, colors.shadow)
    }

    fun drawRight(pen: Pen) {
        val group = selected ?: return
        val colors = pen.skin.page
        pen.heading(name(group), 294)
        rows(pen, rightScroll, group.items.size) { i, area ->
            val total = group.items[i]
            if (pen.hovers(rightScroll.view) && pen.hovers(area)) pen.skin.selection(pen.graphics, area.x, area.y, area.w, area.h, false)
            row(pen, area, labels.stack(total.item), labels.name(total.item), total.count)
        }
        val kinds = labels.counted("stashbook.items", group.items.size.toLong())
        pen.text(labels.tr("stashbook.search.sorted", kinds), 208, 199, colors.muted, colors.shadow)
    }

    private fun rows(pen: Pen, scroll: ScrollArea, count: Int, draw: (Int, Area) -> Unit) {
        val view = scroll.view
        val w = view.w - if (scroll.canScroll()) 8 else 0
        pen.clip(view) {
            for (i in 0 until count) {
                val y = view.y + i * ROW - scroll.offset
                if (y + ROW > view.y && y < view.y + view.h) draw(i, Area(view.x, y, w, ROW))
            }
        }
        scroll.draw(pen)
    }

    private fun row(pen: Pen, area: Area, icon: ItemStack, name: String, count: Long) {
        val colors = pen.skin.page
        val number = labels.count(count)
        val end = area.x + area.w - 4
        val shown = TextLayout.fit(name, area.w - 33 - pen.font.width(number), pen::measure)
        pen.graphics.fakeItem(icon, area.x + 3, area.y + 1)
        pen.text(shown, area.x + 23, area.y + 5, colors.text, colors.shadow)
        pen.textRight(number, end, area.y + 5, colors.number, colors.shadow)
        pen.leader(area.x + 27 + pen.font.width(shown), end - pen.font.width(number) - 3, area.y + 11)
        if (shown != name && pen.hovers(area)) pen.tooltip = listOf(Component.literal(name))
    }

    fun clickLeft(x: Double, y: Double): Boolean {
        select(groups.getOrNull(index(leftScroll, x, y)) ?: return false)
        return true
    }

    fun clickRight(x: Double, y: Double): Boolean {
        places = placesOf(selected?.items?.getOrNull(index(rightScroll, x, y)) ?: return false)
        return true
    }

    private fun index(scroll: ScrollArea, x: Double, y: Double): Int =
        if (scroll.view.contains(x, y)) ((y - scroll.view.y + scroll.offset) / ROW).toInt() else -1

    private companion object {
        const val ROW = 18
        val OTHER by lazy { ItemStack(Items.NAME_TAG) }
    }
}
