package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.ItemTotal

/**
 * Hinter `statistics.xml` und `stock.xml`, das Lager in Zahlen: wovon viel da ist, wovon wenig, und welche Behälter zuletzt offen waren.
 * [changed] wird gerufen, wenn sich [places] öffnet.
 */
class StatisticsPage(private val labels: Labels, val places: PlacesPage, private val actions: BookActions, private val changed: () -> Unit) {
    class Figure(val name: String, val value: String)

    var most: List<StockItem> = emptyList()
        private set
    var least: List<StockItem> = emptyList()
        private set
    var recent: List<ContainerRow> = emptyList()
        private set
    var figures: List<Figure> = emptyList()
        private set

    val empty: Boolean get() = most.isEmpty()
    val emptyTitle: String get() = labels.emptyTitle(true)
    val emptyText: String get() = labels.emptyText(true)
    val hasLeast: Boolean get() = least.isNotEmpty()

    val leftPage: XmlPage = XmlPage.left(StashbookClient.id("statistics"), this)
    val rightPage: XmlPage = XmlPage.right(StashbookClient.id("stock"), this)

    /** [all] nach Menge sortiert, [hits] sind alle Behälter. */
    fun show(all: List<ItemTotal>, hits: List<Hit>) {
        val item = places.total?.item
        most = all.take(MOST).map { StockItem(it, labels) }
        least = all.drop(MOST).takeLast(LEAST).reversed().map { StockItem(it, labels) }
        recent = hits.sortedByDescending { it.container.lastSeen }.take(RECENT).map { ContainerRow(it, null, labels, labels::fillTexts) }
        val containers = hits.map { it.container }
        figures = listOf(
            figure("kinds", labels.count(all.size.toLong())),
            figure("total", labels.count(all.sumOf { it.count })),
            figure("containers", labels.count(containers.size.toLong())),
            figure("worlds", labels.count(containers.flatMap { it.places }.distinctBy { it.world }.size.toLong())),
            figure("slots", "${labels.count(containers.sumOf { it.slots.size.toLong() })}/${labels.count(containers.sumOf { it.size.toLong() })}"),
        )
        places.show(all.firstOrNull { it.item == item })
    }

    private fun figure(name: String, value: String) = Figure(labels.tr("stashbook.statistics.$name"), value)

    fun open(item: StockItem) {
        places.show(item.total)
        changed()
    }

    fun openContainer(row: ContainerRow) = actions.open(row.hit, null)

    private companion object {
        const val MOST = 4
        const val LEAST = 6
        const val RECENT = 4
    }
}
