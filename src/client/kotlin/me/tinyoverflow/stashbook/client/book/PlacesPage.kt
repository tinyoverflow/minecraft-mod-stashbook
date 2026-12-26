package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.ScrollArea
import me.tinyoverflow.bookbinder.api.widget.EntryView
import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.Marker
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.HitGroup
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.ItemTotal
import net.minecraft.world.item.ItemStack

/** Hinter `places.xml`: rechts alle Fundorte eines Items. [back] zeigt den Pfeil zurück. */
class PlacesPage(
    private val labels: Labels,
    private val actions: BookActions,
    val locate: (ItemKey) -> List<HitGroup>,
    val back: Boolean,
) {
    /** Das Item, dessen Fundorte zu sehen sind. */
    var total: ItemTotal? = null
        private set
    var groups: List<HitGroup> = emptyList()
        private set
    var containers: List<ContainerRow> = emptyList()
        private set
    var selected: ContainerRow? = null

    val present: Boolean get() = total != null
    val item: ItemStack get() = total?.let { labels.stack(it.item) } ?: ItemStack.EMPTY
    val name: String get() = total?.let { labels.name(it.item) }.orEmpty()
    val count: String get() = total?.let { labels.count(it.count) }.orEmpty()
    val canOpen: Boolean get() = selected != null
    val canMark: Boolean get() = selected?.hit?.place != null
    val markLabel: String get() = labels.mark(selected?.hit)

    val page: XmlPage = XmlPage.right(StashbookClient.id("places"), this)
    val scroll: ScrollArea? get() = page.find("containers", EntryView::class.java).orElse(null)?.scroll

    fun show(total: ItemTotal?) {
        this.total = total
        groups = total?.let { locate(it.item) }.orEmpty()
        containers = ContainerRow.of(groups, labels) { texts(it, checkNotNull(total).item) }
        selected = containers.firstOrNull()
        scroll?.reset()
    }

    /** Für alle drei Angaben reicht die Zeile nicht, die Verpackung ist wichtiger als das Datum. */
    private fun texts(hit: Hit, item: ItemKey): RowTexts {
        val packaging = labels.packaging(hit, item)
        return RowTexts(
            count = labels.count(hit.count),
            details = listOfNotNull(labels.place(hit), packaging ?: labels.seen(hit.container.lastSeen)).joinToString(" · "),
            tooltip = listOfNotNull(packaging?.let { labels.tr("stashbook.packed", it) }, labels.seenExactly(hit.container.lastSeen)),
        )
    }

    fun close() = show(null)

    fun open() {
        selected?.let { actions.open(it.hit, total?.item) }
    }

    fun mark() {
        selected?.let(::markRow)
    }

    fun markRow(row: ContainerRow) = actions.mark(row.hit)
}

/** Text des Knopfs, der [hit] markiert. */
internal fun Labels.mark(hit: Hit?): String =
    tr(if (hit != null && hit.container.id == Marker.marked) "stashbook.action.unmark" else "stashbook.action.mark")
