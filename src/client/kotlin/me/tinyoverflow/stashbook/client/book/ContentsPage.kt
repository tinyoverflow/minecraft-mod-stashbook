package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.SlotEntry
import me.tinyoverflow.stashbook.core.StoredContainer
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

/** Hinter `contents.xml`: rechts alle Plätze eines Behälters, wie sie beim letzten Öffnen aussahen. [back] zeigt den Pfeil zurück. */
class ContentsPage(private val labels: Labels, private val actions: BookActions, val back: Boolean) {
    /** Ein Platz. Ohne gesuchtes Item sind alle gleich. */
    class Slot(private val entry: SlotEntry?, wanted: ItemKey?, private val labels: Labels) {
        val item: ItemStack = entry?.let(labels::stack) ?: ItemStack.EMPTY
        val count: String = entry?.count?.takeIf { it > 1 }?.toString().orEmpty()
        val highlighted: Boolean = entry != null && wanted != null && (entry.item == wanted || entry.packed(wanted) > 0)
        val faded: Boolean = wanted != null && !highlighted
        val tooltip: List<Component> by lazy { entry?.let { labels.tooltip(item, it.item) }.orEmpty() }
    }

    var hit: Hit? = null
        private set
    val container: StoredContainer? get() = hit?.container
    var slots: List<Slot> = emptyList()
        private set

    val present: Boolean get() = hit != null
    val icon: ItemStack get() = container?.let { labels.icon(it.kind) } ?: ItemStack.EMPTY
    val name: String get() = container?.let(labels::name).orEmpty()
    val subtitle: String get() = hit?.let { listOfNotNull(labels.kind(it.container.kind), labels.place(it)).joinToString(" · ") }.orEmpty()
    val seen: String get() = container?.let { labels.seenExactly(it.lastSeen) }.orEmpty()
    val filled: String get() = container?.let(labels::filled).orEmpty()
    val labelled: Boolean get() = container?.labels.orEmpty().isNotEmpty()
    val label: String get() = labels.tr("stashbook.label.line", container?.labels.orEmpty().joinToString(transform = labels::label))
    val canMark: Boolean get() = hit?.place != null
    val markLabel: String get() = labels.mark(hit)

    val page: XmlPage = XmlPage.right(StashbookClient.id("contents"), this)

    /** [wanted] ist hervorgehoben. */
    fun show(hit: Hit?, wanted: ItemKey?) {
        this.hit = hit
        val entries = hit?.container?.slots.orEmpty().associateBy { it.slot }
        slots = (0 until (hit?.container?.size ?: 0)).map { Slot(entries[it], wanted, labels) }
    }

    fun close() = actions.closeContents()

    fun mark() {
        hit?.let(actions::mark)
    }

    fun remove() {
        container?.let(actions::remove)
    }
}
