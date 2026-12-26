package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.BookField
import me.tinyoverflow.bookbinder.api.BookPage
import me.tinyoverflow.bookbinder.api.BookTab
import me.tinyoverflow.bookbinder.api.BookbinderScreen
import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.ScrollArea
import me.tinyoverflow.bookbinder.api.SearchQuery
import me.tinyoverflow.bookbinder.api.TextLayout
import me.tinyoverflow.bookbinder.api.widget.BookWidget
import me.tinyoverflow.bookbinder.api.widget.SearchField
import me.tinyoverflow.stashbook.client.BookHost
import me.tinyoverflow.stashbook.client.Marker
import me.tinyoverflow.stashbook.client.NoHost
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.ItemKey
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
 * Das aufgeschlagene Buch. Rahmen, Maus und Tastatur übernimmt Bookbinder, hier steht der Inhalt der Seiten.
 * Alle Seiten rechnen in Buchkoordinaten mit dem Ursprung oben links am Einband.
 */
class BookScreen(
    private val stash: Stash,
    private val world: WorldKey,
    private val player: BlockPoint,
    private val host: BookHost = NoHost,
) : BookbinderScreen(Component.translatable("stashbook.title")) {

    var stock: List<StoredContainer> = stash.state.containers
        private set
    private val labels = Labels(Minecraft.getInstance(), stock, stash::worldName)
    private var all = totals(stock, world.server)
    private val search = SearchPage(labels, all, { locate(stock, it, world, player) }) { found = null }
    val containers = ContainersPage(labels) { overview(stock, world, player, it) }
    val categories = CategoriesPage(labels) { locate(stock, it, world, player) }
    val statistics = StatisticsPage(labels) { locate(stock, it, world, player) }
    private var found: ContentsPage? = null

    /** Der Behälter, dessen Plätze gerade rechts zu sehen sind. */
    private val contents get() = if (open == Tab.CONTAINERS) containers.contents else found

    /** Fundorte auf der rechten Seite, verdeckt von [contents]. */
    private val places: PlacesPage?
        get() = when (open) {
            Tab.SEARCH -> search.places
            Tab.CATEGORIES -> categories.places
            Tab.STATISTICS -> statistics.places
            Tab.CONTAINERS, Tab.SETTINGS -> null
        }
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
    private lateinit var containerSearch: SearchField

    /** Behälterzeile des letzten Klicks. */
    private var lastRow: Hit? = null

    val isEmpty get() = stock.isEmpty()
    val query: String get() = search.query.text
    val results get() = search.results

    /** Der Fundort unter jedem Treffer. */
    val nearest get() = search.found.map { it.nearest }
    val selected get() = search.selected?.total?.item
    val groups get() = search.places?.groups.orEmpty()
    val opened: StoredContainer? get() = contents?.container
    fun openedStack(slot: Int): ItemStack? = contents?.stack(slot)
    fun nameOf(item: ItemKey): String = labels.name(item)
    val leftScroll get() = checkNotNull(search.scroll)
    val rightScroll get() = checkNotNull(places).scroll

    /** Item, dessen Fundorte rechts stehen. */
    val located get() = places?.total?.item

    override fun tabs(): List<BookTab> {
        containerSearch = SearchField(SEARCH_FIELD, Component.translatable("stashbook.containers.hint")) { containers.search(it.text) }
        return Tab.entries.map {
            val left = if (it == Tab.SEARCH) search.page else LeftPage(if (it == Tab.CONTAINERS) listOf(containerSearch) else emptyList())
            val right = if (it == Tab.SETTINGS) BookPage.EMPTY else RightPage()
            BookTab(StashbookClient.id(it.name.lowercase()), Component.translatable(it.title), { ItemStack(it.item()) }, left, right)
        }
    }

    override fun initBook() {
        val name = settings.worlds.createField(font)
        addField(BookField(name, WorldsPage.NAME_FIELD, { open == Tab.SETTINGS && settings.category == SettingsPage.Category.WORLDS }, false))
    }

    override fun tabOpened(tab: BookTab) {
        open = Tab.entries.first { it.name.lowercase() == tab.id.path }
        found = null
        if (open == Tab.SETTINGS) return settings.open(settings.category)
        if (staleNames) refresh() else showOverviews()
    }

    fun search(text: String) {
        search.query = SearchQuery.of(text)
    }

    private fun remove(container: StoredContainer) {
        stash.untrack(container.id)
        host.changed(stash)
        refresh()
    }

    private fun worldRenamed() {
        host.changed(stash)
        staleNames = true
    }

    private fun refresh() {
        staleNames = false
        stock = stash.state.containers
        all = totals(stock, world.server)
        found = null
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

    private inner class LeftPage(private val fields: List<BookWidget>) : BookPage {
        override fun widgets() = fields

        /** Die Einstellungen füllen beide Seiten. */
        override fun draw(pen: Pen, delta: Float) {
            if (open == Tab.SETTINGS) return settings.draw(pen, delta)
            pen.heading(labels.tr(open.title), 101)
            if (isEmpty) return drawEmptyHint(pen)
            when (open) {
                Tab.CATEGORIES -> categories.drawLeft(pen)
                Tab.CONTAINERS -> containers.drawLeft(pen)
                Tab.STATISTICS -> statistics.drawLeft(pen)
                Tab.SEARCH, Tab.SETTINGS -> Unit
            }
        }

        override fun click(x: Double, y: Double, doubleClick: Boolean): Boolean {
            if (open == Tab.SETTINGS) return settings.click(x, y)
            return clickLeft(x, y).also { if (it) found = null }
        }

        override fun scrolls(): List<ScrollArea> = when (open) {
            Tab.CATEGORIES -> listOf(categories.leftScroll)
            Tab.CONTAINERS -> listOf(containers.scroll)
            Tab.SEARCH, Tab.STATISTICS -> emptyList()
            Tab.SETTINGS -> if (settings.category == SettingsPage.Category.WORLDS) listOf(settings.worlds.scroll) else emptyList()
        }
    }

    private inner class RightPage : BookPage {
        override fun draw(pen: Pen, delta: Float) {
            if (isEmpty) return
            contents?.let { return it.draw(pen, delta) }
            places?.let { return it.draw(pen) }
            when (open) {
                Tab.CATEGORIES -> categories.drawRight(pen)
                Tab.STATISTICS -> statistics.drawRight(pen)
                else -> Unit
            }
        }

        override fun click(x: Double, y: Double, doubleClick: Boolean) = clickRight(x, y)

        override fun scrolls(): List<ScrollArea> =
            if (contents != null) emptyList()
            else listOfNotNull(places?.scroll ?: categories.rightScroll.takeIf { open == Tab.CATEGORIES })
    }

    private fun drawEmptyHint(pen: Pen) {
        val colors = pen.skin.page
        pen.textCenter(labels.tr("stashbook.empty.title"), 102, 80, colors.heading, colors.shadow)
        TextLayout.wrap(labels.tr("stashbook.empty.hint"), 160, pen::measure, 5).forEachIndexed { i, line ->
            pen.textCenter(line, 102, 96 + i * 10, colors.muted, colors.shadow)
        }
    }

    /** Zweimal schnell geklickt zählt nur auf derselben Zeile als Doppelklick. */
    override fun clickPages(x: Double, y: Double, doubleClick: Boolean): Boolean {
        val before = lastRow.takeIf { doubleClick }
        lastRow = null
        val clicked = super.clickPages(x, y, doubleClick)
        val row = lastRow
        if (row != null && row.container.id == before?.container?.id) {
            lastRow = null
            mark(row)
        }
        return clicked
    }

    /** Markiert den Behälter und schließt das Buch. War er schon markiert, endet die Markierung und das Buch bleibt offen. */
    private fun mark(hit: Hit) {
        if (!Marker.toggle(stash, hit)) return
        val world = hit.place?.world?.takeIf { it != world }?.let(labels::world)
        val where = listOfNotNull(world, hit.distance?.let { labels.place(hit) }, labels.coordinates(hit)).joinToString(" · ")
        minecraft.player?.sendOverlayMessage(Component.translatable("stashbook.marked", labels.name(hit.container), where))
        onClose()
    }

    private fun clickLeft(x: Double, y: Double): Boolean = when (open) {
        Tab.CATEGORIES -> categories.clickLeft(x, y)
        Tab.STATISTICS -> statistics.clickLeft(x, y)
        Tab.CONTAINERS -> {
            lastRow = containers.clickLeft(x, y)
            lastRow != null
        }
        Tab.SEARCH, Tab.SETTINGS -> false
    }

    private fun clickRight(x: Double, y: Double): Boolean {
        contents?.let { return clickContents(it, x, y) }
        places?.let { return clickPlaces(it, x, y) }
        return when (open) {
            Tab.CATEGORIES -> categories.clickRight(x, y)
            Tab.STATISTICS -> {
                val hit = statistics.clickRight(x, y) ?: return false
                found = ContentsPage(labels, hit, wanted = null, back = true)
                true
            }
            else -> false
        }
    }

    private fun clickContents(page: ContentsPage, x: Double, y: Double): Boolean {
        if (page.clickRemove(x, y)) {
            if (page.removeConfirmed) remove(page.container)
        } else if (page.hit.place != null && ContentsPage.MARK_BUTTON.contains(x, y)) {
            mark(page.hit)
        } else if (page.clickBack(x, y)) {
            found = null
        } else {
            return false
        }
        return true
    }

    private fun clickPlaces(page: PlacesPage, x: Double, y: Double): Boolean {
        val hit = page.hit
        if (page.clickBack(x, y)) {
            categories.closePlaces()
            statistics.closePlaces()
        } else if (hit != null && CONTENTS_BUTTON.contains(x, y)) {
            found = ContentsPage(labels, hit, page.total.item, back = true)
        } else if (hit?.place != null && MARK_BUTTON.contains(x, y)) {
            mark(hit)
        } else {
            lastRow = page.click(x, y)
            return lastRow != null
        }
        return true
    }

    enum class Tab(val item: () -> Item, val title: String) {
        SEARCH({ Items.SPYGLASS }, "stashbook.tab.search"),
        CATEGORIES({ Items.BOOKSHELF }, "stashbook.tab.categories"),
        CONTAINERS({ Items.CHEST }, "stashbook.tab.containers"),
        STATISTICS({ Items.WRITABLE_BOOK }, "stashbook.tab.statistics"),
        SETTINGS({ Items.COMPARATOR }, "stashbook.tab.settings"),
    }

    companion object {
        private val SEARCH_FIELD = Area(14, 32, 176, 16)
        val CONTENTS_BUTTON = Area(206, 190, 86, 17)
        val MARK_BUTTON = Area(296, 190, 86, 17)
        val BACK_BUTTON = Area(206, 10, 16, 17)

        fun tabArea(tab: Tab): Area = BookbinderScreen.tabArea(tab.ordinal)
        fun tabIcon(tab: Tab, active: Boolean): Area = BookbinderScreen.tabIcon(tab.ordinal, active)
    }
}
