package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.ScrollArea
import me.tinyoverflow.bookbinder.api.widget.EntryView
import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.ItemCategories
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.ItemGroup
import me.tinyoverflow.stashbook.core.ItemTotal
import me.tinyoverflow.stashbook.core.groupedBy
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * Hinter `categories.xml` und `category.xml`: links die Gruppen des Kreativmenüs, rechts deren Gegenstände, beides nach Menge.
 * Ein Klick auf einen Gegenstand öffnet [places]. [changed] wird bei jeder neuen Gruppe gerufen.
 */
class CategoriesPage(private val labels: Labels, val places: PlacesPage, private val changed: () -> Unit) {
    class Category(val group: ItemGroup<CreativeModeTab?>, private val labels: Labels) {
        val item: ItemStack get() = group.key?.iconItem ?: OTHER
        val name: String get() = group.key?.displayName?.string ?: labels.tr("stashbook.categories.other")
        val count: String get() = labels.count(group.count)
        val items: List<StockItem> = group.items.map { StockItem(it, labels) }
    }

    var categories: List<Category> = emptyList()
        private set
    private var chosen: Category? = null
    var selected: Category?
        get() = chosen
        set(value) {
            chosen = value
            places.close()
            rightScroll?.reset()
            changed()
        }

    val groups: List<ItemGroup<CreativeModeTab?>> get() = categories.map { it.group }
    val empty: Boolean get() = categories.isEmpty()
    val emptyTitle: String get() = labels.emptyTitle(true)
    val emptyText: String get() = labels.emptyText(true)
    val summary: String get() = sorted(groups.sumOf { it.items.size })

    /** Name und Gegenstände der gewählten Gruppe. */
    val title: String get() = chosen?.name.orEmpty()
    val items: List<StockItem> get() = chosen?.items.orEmpty()
    val itemSummary: String get() = sorted(items.size)

    val leftPage: XmlPage = XmlPage.left(StashbookClient.id("categories"), this)
    val rightPage: XmlPage = XmlPage.right(StashbookClient.id("category"), this)
    val leftScroll: ScrollArea? get() = scrollOf(leftPage)
    val rightScroll: ScrollArea? get() = scrollOf(rightPage)

    private fun scrollOf(page: XmlPage) = page.find("list", EntryView::class.java).orElse(null)?.scroll

    private fun sorted(count: Int) = labels.tr("stashbook.search.sorted.amount", labels.counted("stashbook.items", count.toLong()))

    /** Neuer Bestand. Gruppe und Item bleiben gewählt, wenn es sie noch gibt. */
    fun show(all: List<ItemTotal>) {
        val item = places.total?.item
        categories = all.groupedBy(ItemCategories::of).map { Category(it, labels) }
        val before = chosen
        val again = categories.firstOrNull { before != null && it.group.key == before.group.key }
        chosen = again ?: categories.firstOrNull()
        if (again == null) rightScroll?.reset()
        places.show(chosen?.group?.items?.firstOrNull { it.item == item })
    }

    fun open(item: StockItem) = places.show(item.total)

    private companion object {
        val OTHER by lazy { ItemStack(Items.NAME_TAG) }
    }
}
