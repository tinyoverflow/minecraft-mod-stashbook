package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.ScrollArea
import me.tinyoverflow.bookbinder.api.SearchQuery
import me.tinyoverflow.bookbinder.api.widget.EntryView
import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.HitGroup
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.ItemTotal
import me.tinyoverflow.stashbook.core.matching
import net.minecraft.network.chat.Component

/**
 * Hinter `search.xml`: links der Bestand als Raster oder Trefferliste. Rechts stehen die Fundorte des gewählten Items.
 * [changed] wird bei jeder neuen Suche oder Auswahl gerufen.
 */
class SearchPage(
    private val labels: Labels,
    private var all: List<ItemTotal>,
    val places: PlacesPage,
    private val changed: () -> Unit,
) {
    /** Ein Item auf der linken Seite. Der Fundort steht erst fest, wenn die Zeile zu sehen ist. */
    class Found(total: ItemTotal, labels: Labels, locate: (ItemKey) -> List<HitGroup>) : StockItem(total, labels) {
        /** Der nächste Behälter in dieser Welt, sonst der mit der größten Menge. */
        val nearest: String by lazy { locate(total.item).firstOrNull()?.hits?.firstOrNull()?.let(::where).orEmpty() }
        override val tooltip: List<Component> get() = tooltipOf(listOf(name, count, nearest))

        /** Die Entfernung steht vorn, damit sie bei langen Namen nicht abgeschnitten wird. */
        private fun where(hit: Hit): String {
            val place = if (hit.distance != null) labels.place(hit) else hit.place?.world?.let(labels::world)
            return listOfNotNull(place, labels.name(hit.container)).joinToString(" · ")
        }
    }

    private val entries = HashMap<ItemTotal, Found>()
    var found: List<Found> = emptyList()
        private set
    val results: List<ItemTotal> get() = found.map { it.total }

    var query: SearchQuery = SearchQuery.EMPTY
        set(value) {
            field = value
            show()
            scroll?.reset()
            changed()
        }

    private var chosen: Found? = null
    var selected: Found?
        get() = chosen
        set(value) {
            select(value)
            changed()
        }

    val searching: Boolean get() = query.text.isNotBlank()
    val empty: Boolean get() = all.isEmpty()
    val emptyTitle: String get() = labels.emptyTitle(empty)
    val emptyText: String get() = labels.emptyText(empty)
    val summary: String
        get() {
            val count = labels.counted("stashbook.items", found.size.toLong())
            return if (searching) count else labels.tr("stashbook.search.sorted", count)
        }

    val page: XmlPage = XmlPage.left(StashbookClient.id("search"), this)
    val scroll: ScrollArea? get() = page.find(if (searching) "list" else "grid", EntryView::class.java).orElse(null)?.scroll

    init {
        show()
    }

    /** Neuer Bestand bei gleicher Suche. Die Auswahl bleibt, wenn es sie noch gibt. */
    fun refresh(all: List<ItemTotal>) {
        val item = selected?.total?.item
        this.all = all
        entries.clear()
        show()
        found.firstOrNull { it.total.item == item }?.let(::select)
    }

    private fun show() {
        found = all.matching(query.text, labels::name).map { entries.getOrPut(it) { Found(it, labels, places.locate) } }
        select(found.firstOrNull())
    }

    private fun select(value: Found?) {
        chosen = value
        places.show(value?.total)
    }
}
