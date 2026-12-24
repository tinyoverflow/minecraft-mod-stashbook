package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.HitGroup
import io.github.tinyoverflow.stashbook.core.StoredContainer

/** Links alle Behälter nach Welt, rechts der Inhalt des gewählten. */
class ContainersPage(private val labels: Labels, private val find: ((StoredContainer) -> Boolean) -> List<HitGroup>) {
    private val list = ContainerList(labels, Area(14, 48, 176, 146), barX = 185, onPanel = false)
    var query = ""
        private set
    var contents: ContentsPage? = null
        private set
    val groups get() = list.groups
    val scroll get() = list.scroll

    /** Überschriften der Welten, wie sie gerade dastehen. */
    val titles get() = list.titles

    init {
        show(null)
    }

    fun search(text: String) {
        query = text
        show(null)
    }

    /** Der Bestand hat sich geändert. Fehlt der gewählte Behälter, rückt der nächste nach. */
    fun refresh() {
        val hits = groups.flatMap { it.hits }.map { it.container.id }
        val index = hits.indexOf(list.selected?.container?.id)
        val left = find(::matches).flatMap { it.hits }.mapTo(HashSet()) { it.container.id }
        show((hits.drop(index.coerceAtLeast(0)) + hits.take(index.coerceAtLeast(0)).reversed()).firstOrNull { it in left })
    }

    private fun matches(container: StoredContainer): Boolean {
        val needle = query.trim().lowercase()
        return needle in labels.name(container).lowercase() || needle in labels.kind(container.kind).lowercase()
    }

    private fun show(keep: String?) {
        list.show(find(::matches), keep)
        openSelected()
    }

    private fun openSelected() {
        contents = list.selected?.let { ContentsPage(labels, it, wanted = null, back = false) }
    }

    fun drawLeft(pen: Pen) {
        val colors = pen.skin.page
        if (groups.isEmpty()) pen.textCenter(labels.tr("stashbook.search.empty"), 102, 90, colors.muted, colors.shadow)
        list.draw(pen) { hit ->
            val seen = labels.seen(hit.container.lastSeen)
            ContainerList.Texts(
                count = "${hit.count}/${hit.container.size}",
                details = listOfNotNull(labels.place(hit), seen).joinToString(" · "),
                tooltip = listOf(labels.filled(hit.container), labels.seenExactly(hit.container.lastSeen)),
            )
        }
        pen.text(labels.counted("stashbook.containers", groups.sumOf { it.hits.size }.toLong()), 16, 199, colors.muted, colors.shadow)
    }

    fun clickLeft(x: Double, y: Double): Hit? {
        val before = list.selected
        val hit = list.click(x, y) ?: return null
        if (hit != before) openSelected()
        return hit
    }
}
