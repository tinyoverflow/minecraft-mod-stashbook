package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.ScrollArea
import me.tinyoverflow.bookbinder.api.widget.EntryView
import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.HitGroup
import me.tinyoverflow.stashbook.core.StoredContainer

/** Hinter `containers.xml`: links alle Behälter nach Welt, rechts der Inhalt des gewählten. */
class ContainersPage(
    private val labels: Labels,
    private val actions: BookActions,
    private val find: ((StoredContainer) -> Boolean) -> List<HitGroup>,
) {
    val contents = ContentsPage(labels, actions, back = false)
    var groups: List<HitGroup> = emptyList()
        private set
    var containers: List<ContainerRow> = emptyList()
        private set
    var query: String = ""
        set(value) {
            field = value
            show(null)
        }
    var selected: ContainerRow? = null
        set(value) {
            if (value?.hit != field?.hit) contents.show(value?.hit, wanted = null)
            field = value
        }

    val empty: Boolean get() = find { true }.isEmpty()
    val emptyTitle: String get() = labels.emptyTitle(empty)
    val emptyText: String get() = labels.emptyText(empty)
    val summary: String get() = labels.counted("stashbook.containers", containers.size.toLong())

    /** Überschriften der Welten. */
    val titles: List<String> get() = containers.map { it.world }.distinct()

    val page: XmlPage = XmlPage.left(StashbookClient.id("containers"), this)
    val scroll: ScrollArea? get() = page.find("containers", EntryView::class.java).orElse(null)?.scroll

    init {
        show(null)
    }

    /** Der Bestand hat sich geändert. Fehlt der gewählte Behälter, rückt der nächste nach. */
    fun refresh() {
        val before = containers.map { it.hit.container.id }
        val index = before.indexOf(selected?.hit?.container?.id).coerceAtLeast(0)
        val left = find(::matches).flatMap { it.hits }.mapTo(HashSet()) { it.container.id }
        show((before.drop(index) + before.take(index).reversed()).firstOrNull { it in left })
    }

    private fun matches(container: StoredContainer): Boolean {
        val needle = query.trim().lowercase()
        return needle in labels.name(container).lowercase() || needle in labels.kind(container.kind).lowercase()
    }

    /** Wählt den Behälter [keep] oder den ersten. */
    private fun show(keep: String?) {
        groups = find(::matches)
        containers = ContainerRow.of(groups, labels, labels::fillTexts)
        val kept = containers.firstOrNull { it.hit.container.id == keep }
        selected = kept ?: containers.firstOrNull()
        if (kept == null) scroll?.reset()
    }

    fun markRow(row: ContainerRow) = actions.mark(row.hit)
}
