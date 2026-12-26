package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.BookPage
import me.tinyoverflow.bookbinder.api.BookTab
import me.tinyoverflow.bookbinder.api.BookbinderScreen
import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.SearchQuery
import me.tinyoverflow.bookbinder.api.widget.BookWidget
import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.BookHost
import me.tinyoverflow.stashbook.client.Marker
import me.tinyoverflow.stashbook.client.NoHost
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.ItemTotal
import me.tinyoverflow.stashbook.core.Stash
import me.tinyoverflow.stashbook.core.StoredContainer
import me.tinyoverflow.stashbook.core.WorldKey
import me.tinyoverflow.stashbook.core.locate
import me.tinyoverflow.stashbook.core.overview
import me.tinyoverflow.stashbook.core.totals
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * Das aufgeschlagene Buch. Die Seiten stehen in `assets/stashbook/bookbinder`, ihre Daten kommen aus den Klassen daneben.
 * Hier steht, welche Seite gerade offen ist und was auf mehreren gebraucht wird.
 */
class BookScreen(
    private val stash: Stash,
    private val world: WorldKey,
    private val player: BlockPoint,
    private val host: BookHost = NoHost,
) : BookbinderScreen(Component.translatable("stashbook.title")), BookActions {

    var stock: List<StoredContainer> = stash.state.containers
        private set
    private val labels = Labels(Minecraft.getInstance(), stock, stash::worldName)
    private var all: List<ItemTotal> = totals(stock, world.server)

    /** Inhalt eines Behälters, der von einer anderen Seite aus geöffnet wurde. */
    private val found = ContentsPage(labels, this, back = true)
    private val search = SearchPage(labels, all, places(back = false), ::closeContents)
    val containers = ContainersPage(labels, this) { overview(stock, world, player, it) }
    val categories = CategoriesPage(labels, places(back = true), ::closeContents)
    val statistics = StatisticsPage(labels, places(back = true), this, ::closeContents)
    val settings = SettingsPage(
        labels,
        WorldsPage(labels, stash, world, renamed = ::worldRenamed) {
            host.changed(stash)
            refresh()
        },
        DataPage(labels, stash) {
            host.wiped(stash)
            refresh()
        },
    )

    /** Seit dem letzten Aufbau der Listen hat eine Welt einen anderen Namen bekommen. */
    private var staleNames = false
    private var open = Tab.SEARCH

    /** Fundorte der offenen Seite, verdeckt von [found]. */
    private val places: PlacesPage?
        get() = when (open) {
            Tab.SEARCH -> search.places
            Tab.CATEGORIES -> categories.places
            Tab.STATISTICS -> statistics.places
            Tab.CONTAINERS, Tab.SETTINGS -> null
        }

    val isEmpty get() = stock.isEmpty()
    val query: String get() = search.query.text
    val results get() = search.results

    /** Der Fundort unter jedem Treffer. */
    val nearest get() = search.found.map { it.nearest }
    val selected get() = search.selected?.total?.item
    val groups get() = search.places.groups
    private val contents get() = if (open == Tab.CONTAINERS) containers.contents else found
    val opened: StoredContainer? get() = contents.container
    fun openedStack(slot: Int): ItemStack? = contents.slots.getOrNull(slot)?.item
    fun nameOf(item: ItemKey): String = labels.name(item)
    val leftScroll get() = checkNotNull(search.scroll)
    val rightScroll get() = checkNotNull(places?.scroll)

    /** Item, dessen Fundorte rechts stehen. */
    val located get() = places?.total?.item

    /** Diese Fundorte. */
    val locations: List<ContainerRow> get() = places?.containers.orEmpty()

    val leftPage: XmlPage get() = leftPage(open)
    val rightPage: XmlPage?
        get() = when {
            open == Tab.SETTINGS -> settings.rightPage
            isEmpty -> null
            open == Tab.CONTAINERS -> containers.contents.page
            found.present -> found.page
            places?.present == true -> places?.page
            open == Tab.CATEGORIES -> categories.rightPage
            open == Tab.STATISTICS -> statistics.rightPage
            else -> null
        }

    private fun places(back: Boolean) = PlacesPage(labels, this, { locate(stock, it, world, player) }, back)

    private fun leftPage(tab: Tab): XmlPage = when (tab) {
        Tab.SEARCH -> search.page
        Tab.CATEGORIES -> categories.leftPage
        Tab.CONTAINERS -> containers.page
        Tab.STATISTICS -> statistics.leftPage
        Tab.SETTINGS -> settings.leftPage
    }

    /** Je nach Auswahl steht rechts eine andere Seite. */
    private val right = object : BookPage {
        override fun draw(pen: Pen, delta: Float) {
            rightPage?.draw(pen, delta)
        }

        override fun widgets(): List<BookWidget> = rightPage?.widgets().orEmpty()
    }

    override fun tabs(): List<BookTab> = Tab.entries.map {
        BookTab(StashbookClient.id(it.name.lowercase()), Component.translatable(it.title), { ItemStack(it.item()) }, leftPage(it), right)
    }

    override fun tabOpened(tab: BookTab) {
        open = Tab.entries.first { it.name.lowercase() == tab.id.path }
        closeContents()
        if (open == Tab.SETTINGS) return settings.refresh()
        if (staleNames) refresh() else showOverviews()
    }

    fun search(text: String) {
        search.query = SearchQuery.of(text)
    }

    override fun open(hit: Hit, wanted: ItemKey?) = found.show(hit, wanted)

    override fun closeContents() = found.show(null, null)

    override fun remove(container: StoredContainer) {
        stash.untrack(container.id)
        host.changed(stash)
        refresh()
    }

    /** War der Behälter noch nicht markiert, schließt sich das Buch. Beim Aufheben bleibt es offen. */
    override fun mark(hit: Hit) {
        if (!Marker.toggle(stash, hit)) return
        val world = hit.place?.world?.takeIf { it != world }?.let(labels::world)
        val where = listOfNotNull(world, hit.distance?.let { labels.place(hit) }, labels.coordinates(hit)).joinToString(" · ")
        minecraft.player?.sendOverlayMessage(Component.translatable("stashbook.marked", labels.name(hit.container), where))
        onClose()
    }

    private fun worldRenamed() {
        host.changed(stash)
        staleNames = true
    }

    private fun refresh() {
        staleNames = false
        stock = stash.state.containers
        all = totals(stock, world.server)
        closeContents()
        search.refresh(all)
        containers.refresh()
        showOverviews()
    }

    /** Kategorien und Statistik rechnen erst, wenn sie zu sehen sind. */
    private fun showOverviews() = when (open) {
        Tab.CATEGORIES -> categories.show(all)
        Tab.STATISTICS -> statistics.show(all, overview(stock, world, player) { true }.flatMap { it.hits })
        else -> Unit
    }

    fun toScreen(x: Double, y: Double): Pair<Double, Double> = screenX(x) to screenY(y)

    enum class Tab(val item: () -> Item, val title: String) {
        SEARCH({ Items.SPYGLASS }, "stashbook.tab.search"),
        CATEGORIES({ Items.BOOKSHELF }, "stashbook.tab.categories"),
        CONTAINERS({ Items.CHEST }, "stashbook.tab.containers"),
        STATISTICS({ Items.WRITABLE_BOOK }, "stashbook.tab.statistics"),
        SETTINGS({ Items.COMPARATOR }, "stashbook.tab.settings"),
    }

    companion object {
        fun tabArea(tab: Tab): Area = BookbinderScreen.tabArea(tab.ordinal)
        fun tabIcon(tab: Tab, active: Boolean): Area = BookbinderScreen.tabIcon(tab.ordinal, active)
    }
}
