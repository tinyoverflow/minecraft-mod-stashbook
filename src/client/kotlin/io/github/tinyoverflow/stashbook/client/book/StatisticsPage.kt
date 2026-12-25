package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.Pen
import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.HitGroup
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.ItemTotal
import net.minecraft.network.chat.Component

/** Das Lager in Zahlen: wovon viel da ist, wovon wenig, und welche Behälter zuletzt offen waren. */
class StatisticsPage(private val labels: Labels, private val locate: (ItemKey) -> List<HitGroup>) {
    var most: List<ItemTotal> = emptyList()
        private set
    var least: List<ItemTotal> = emptyList()
        private set
    var recent: List<Hit> = emptyList()
        private set
    var numbers: List<Pair<String, String>> = emptyList()
        private set
    var places: PlacesPage? = null
        private set

    /** [all] nach Menge sortiert, [hits] sind alle Behälter. */
    fun show(all: List<ItemTotal>, hits: List<Hit>) {
        val item = places?.total?.item
        most = all.take(MOST)
        least = all.drop(MOST).takeLast(LEAST).reversed()
        recent = hits.sortedByDescending { it.container.lastSeen }.take(RECENT)
        val containers = hits.map { it.container }
        numbers = listOf(
            "stashbook.statistics.kinds" to labels.count(all.size.toLong()),
            "stashbook.statistics.total" to labels.count(all.sumOf { it.count }),
            "stashbook.statistics.containers" to labels.count(containers.size.toLong()),
            "stashbook.statistics.worlds" to labels.count(containers.flatMap { it.places }.distinctBy { it.world }.size.toLong()),
            "stashbook.statistics.slots" to "${labels.count(containers.sumOf { it.slots.size.toLong() })}/${labels.count(containers.sumOf { it.size.toLong() })}",
        )
        places = all.firstOrNull { it.item == item }?.let(::placesOf)
    }

    private fun placesOf(total: ItemTotal) = PlacesPage(labels, total, locate, back = true)

    fun closePlaces() {
        places = null
    }

    fun drawLeft(pen: Pen) {
        section(pen, "stashbook.statistics.most", 16, 36)
        most.forEachIndexed { i, total -> item(pen, mostArea(i), total, size = 2) }
        if (least.isEmpty()) return
        section(pen, "stashbook.statistics.least", 16, 120)
        least.forEachIndexed { i, total -> item(pen, leastArea(i), total, size = 1) }
        val colors = pen.skin.page
        pen.text(labels.tr("stashbook.statistics.hint"), 16, 199, colors.muted, colors.shadow)
    }

    private fun section(pen: Pen, key: String, x: Int, y: Int) {
        val colors = pen.skin.page
        pen.text(labels.tr(key), x, y, colors.heading, colors.shadow)
        pen.line(x, y + 10, 172, colors.line)
    }

    private fun item(pen: Pen, area: Area, total: ItemTotal, size: Int) {
        val colors = pen.skin.page
        val hovered = pen.hovers(area)
        if (hovered) {
            pen.skin.selection(pen.graphics, area.x, area.y, area.w, area.h, false)
            pen.tooltip = listOf(Component.literal(labels.name(total.item)), Component.literal(labels.count(total.count)))
        }
        val pose = pen.graphics.pose()
        pose.pushMatrix()
        pose.translate(area.x + (area.w - 16 * size) / 2f, area.y + 3f)
        pose.scale(size.toFloat(), size.toFloat())
        pen.graphics.fakeItem(labels.stack(total.item), 0, 0)
        pose.popMatrix()
        val count = labels.count(total.count).takeIf { pen.font.width(it) <= area.w } ?: labels.shortCount(total.count)
        pen.textCenter(count, area.x + area.w / 2, area.y + 16 * size + 6, colors.number, colors.shadow)
    }

    fun drawRight(pen: Pen) {
        val colors = pen.skin.page
        pen.heading(labels.tr("stashbook.statistics.stock"), 294)
        numbers.forEachIndexed { i, (key, value) ->
            val y = 32 + i * 12
            val name = labels.tr(key)
            pen.text(name, 208, y, colors.text, colors.shadow)
            pen.textRight(value, 380, y, colors.number, colors.shadow)
            pen.leader(212 + pen.font.width(name), 377 - pen.font.width(value), y + 6)
        }
        section(pen, "stashbook.statistics.recent", 208, 102)
        recent.forEachIndexed { i, hit ->
            val area = recentArea(i)
            if (pen.hovers(area)) pen.skin.selection(pen.graphics, area.x, area.y, area.w, area.h, false)
            pen.containerRow(labels, hit, area, colors, labels.fillTexts(hit))
        }
    }

    fun clickLeft(x: Double, y: Double): Boolean {
        val total = most.indices.firstOrNull { mostArea(it).contains(x, y) }?.let(most::get)
            ?: least.indices.firstOrNull { leastArea(it).contains(x, y) }?.let(least::get)
            ?: return false
        places = placesOf(total)
        return true
    }

    fun clickRight(x: Double, y: Double): Hit? = recent.indices.firstOrNull { recentArea(it).contains(x, y) }?.let(recent::get)

    companion object {
        private const val MOST = 4
        private const val LEAST = 6
        private const val RECENT = 4

        fun mostArea(index: Int) = Area(14 + index * 44, 51, 44, 50)
        fun leastArea(index: Int) = Area(14 + index * 29, 135, 29, 34)
        fun recentArea(index: Int) = Area(206, 115 + index * 22, 176, 22)
    }
}
