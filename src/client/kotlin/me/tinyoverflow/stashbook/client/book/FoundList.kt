package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.widget.BookWidget
import me.tinyoverflow.bookbinder.api.widget.Composite
import me.tinyoverflow.bookbinder.api.widget.EntryView
import me.tinyoverflow.bookbinder.api.widget.Length
import me.tinyoverflow.stashbook.client.Session
import me.tinyoverflow.stashbook.client.StockAccess
import me.tinyoverflow.stashbook.core.Hit
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.world.item.Item

/** Alle Fundorte eines Items für die Bücher anderer Mods. Ein Klick auf eine Zeile markiert den Behälter in der Welt. */
class FoundList(private val item: () -> Item?) : Composite() {
    private val entries = EntryView<ContainerRow>(1, { ContainerTile(it, whole = true) }, {})
    private var shown: Pair<Item?, Int>? = null

    init {
        entries.setGroups({ it.group }, ::WorldHeader)
        entries.setHint(Component.translatable("stashbook.found.none"), Component.empty())
        setContent(entries)
        height = Length.FILL
    }

    /** Die Reihenfolge bleibt, solange sich nichts ändert, auch wenn der Spieler im Buch weiterläuft. */
    private fun refresh() {
        val now = item() to Session.changes
        if (now == shown) return
        val another = now.first != shown?.first
        shown = now
        val stash = Session.stash
        val labels = Labels(Minecraft.getInstance(), emptyList()) { stash?.worldName(it) }
        entries.setEntries(ContainerRow.of(now.first?.let(StockAccess::locate).orEmpty(), labels) { texts(it, labels) })
        if (another) entries.scroll.reset()
    }

    private fun texts(hit: Hit, labels: Labels) = RowTexts(
        count = labels.count(hit.count),
        details = listOfNotNull(labels.place(hit), labels.seen(hit.container.lastSeen)).joinToString(" · "),
        tooltip = listOf(labels.seenExactly(hit.container.lastSeen)),
    )

    override fun getChildren(): List<BookWidget> {
        refresh()
        return super.getChildren()
    }

    override fun draw(pen: Pen, delta: Float) {
        refresh()
        super.draw(pen, delta)
    }
}
