package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.BookField
import io.github.tinyoverflow.bookbinder.api.BookPage
import io.github.tinyoverflow.bookbinder.api.BookTab
import io.github.tinyoverflow.bookbinder.api.BookbinderScreen
import io.github.tinyoverflow.bookbinder.api.Pen
import io.github.tinyoverflow.bookbinder.api.ScrollArea
import io.github.tinyoverflow.bookbinder.api.TextLayout
import io.github.tinyoverflow.stashbook.client.BookHost
import io.github.tinyoverflow.stashbook.client.Marker
import io.github.tinyoverflow.stashbook.client.NoHost
import io.github.tinyoverflow.stashbook.client.StashbookClient
import io.github.tinyoverflow.stashbook.core.BlockPoint
import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.Stash
import io.github.tinyoverflow.stashbook.core.StoredContainer
import io.github.tinyoverflow.stashbook.core.WorldKey
import io.github.tinyoverflow.stashbook.core.locate
import io.github.tinyoverflow.stashbook.core.matching
import io.github.tinyoverflow.stashbook.core.overview
import io.github.tinyoverflow.stashbook.core.totals
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.EditBox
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
    private val search = SearchPage(labels, all) { locate(stock, it, world, player) }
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
    private lateinit var input: EditBox

    /** Behälterzeile des letzten Klicks. */
    private var lastRow: Hit? = null

    val isEmpty get() = stock.isEmpty()
    val query get() = search.query
    val results get() = search.results
    val selected get() = search.selected?.item
    val groups get() = search.places?.groups.orEmpty()
    val opened: StoredContainer? get() = contents?.container
    fun openedStack(slot: Int): ItemStack? = contents?.stack(slot)
    fun nameOf(item: ItemKey): String = labels.name(item)
    val leftScroll get() = search.leftScroll
    val rightScroll get() = checkNotNull(places).scroll

    /** Item, dessen Fundorte rechts stehen. */
    val located get() = places?.total?.item

    override fun tabs() = Tab.entries.map {
        val right = if (it == Tab.SETTINGS) BookPage.EMPTY else RightPage()
        BookTab(StashbookClient.id(it.name.lowercase()), Component.translatable(it.title), { ItemStack(it.item()) }, LeftPage(), right)
    }

    override fun initBook() {
        val x = 20 + font.width(labels.tr("stashbook.search.label"))
        input = EditBox(font, x, 31, 188 - x, 10, Component.translatable("stashbook.search.label"))
        input.isBordered = false
        input.setTextShadow(false)
        input.setMaxLength(64)
        input.value = typed
        input.setResponder(::onQuery)
        addField(BookField(input, Area(x - 2, 28, 190 - x, 14), { open.searches }, true))

        val name = settings.worlds.createField(font)
        addField(BookField(name, WorldsPage.NAME_FIELD, { open == Tab.SETTINGS && settings.category == SettingsPage.Category.WORLDS }, false))
    }

    override fun tabOpened(tab: BookTab) {
        open = Tab.entries.first { it.name.lowercase() == tab.id.path }
        found = null
        if (open == Tab.SETTINGS) return settings.open(settings.category)
        if (staleNames) refresh() else showOverviews()
        if (open.searches) input.value = typed
    }

    private val typed get() = if (open == Tab.CONTAINERS) containers.query else search.query

    private fun onQuery(text: String) {
        if (text == typed) return
        if (open == Tab.CONTAINERS) containers.search(text) else search(text)
    }

    fun search(text: String) {
        found = null
        search.search(text, all.matching(text, labels::name))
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
        search.refresh(all.matching(search.query, labels::name))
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

    private inner class LeftPage : BookPage {
        /** Die Einstellungen füllen beide Seiten. */
        override fun draw(pen: Pen, delta: Float) {
            if (open == Tab.SETTINGS) return settings.draw(pen, delta)
            if (open.searches) drawSearchField(pen, delta) else pen.heading(labels.tr(open.title), 101)
            if (isEmpty) return drawEmptyHint(pen)
            when (open) {
                Tab.SEARCH -> search.drawLeft(pen)
                Tab.CATEGORIES -> categories.drawLeft(pen)
                Tab.CONTAINERS -> containers.drawLeft(pen)
                Tab.STATISTICS -> statistics.drawLeft(pen)
                Tab.SETTINGS -> Unit
            }
        }

        override fun click(x: Double, y: Double, doubleClick: Boolean): Boolean {
            if (open == Tab.SETTINGS) return settings.click(x, y)
            return clickLeft(x, y).also { if (it) found = null }
        }

        override fun scrolls(): List<ScrollArea> = when (open) {
            Tab.SEARCH -> listOf(leftScroll)
            Tab.CATEGORIES -> listOf(categories.leftScroll)
            Tab.CONTAINERS -> listOf(containers.scroll)
            Tab.STATISTICS -> emptyList()
            Tab.SETTINGS -> if (settings.category == SettingsPage.Category.WORLDS) listOf(settings.worlds.scroll) else emptyList()
        }
    }

    private inner class RightPage : BookPage {
        override fun draw(pen: Pen, delta: Float) {
            if (isEmpty) return
            contents?.let { return it.draw(pen) }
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

    private fun drawSearchField(pen: Pen, delta: Float) {
        val skin = pen.skin
        val colors = skin.page
        pen.textCenter(if (open == Tab.CONTAINERS) labels.tr(open.title) else title.string, 101, 13, colors.heading, colors.shadow)
        pen.line(40, 23, 122, colors.line)
        pen.text(labels.tr("stashbook.search.label"), 16, 31, colors.muted, colors.shadow)
        skin.searchField(pen.graphics, input.x - 2, 28, 190 - input.x, 14)
        input.setTextColor(skin.field.color)
        input.setTextShadow(skin.field.shadow)
        if (input.value.isEmpty()) pen.text(labels.tr(if (open == Tab.CONTAINERS) "stashbook.containers.hint" else "stashbook.search.hint"), input.x + 4, input.y, skin.fieldHint)
        input.extractRenderState(pen.graphics, pen.mouseX.toInt(), pen.mouseY.toInt(), delta)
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
        Tab.SEARCH -> search.clickLeft(x, y)
        Tab.CATEGORIES -> categories.clickLeft(x, y)
        Tab.STATISTICS -> statistics.clickLeft(x, y)
        Tab.CONTAINERS -> {
            lastRow = containers.clickLeft(x, y)
            lastRow != null
        }
        Tab.SETTINGS -> false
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

    /** [searches]: Die Seite hat ein Suchfeld. */
    enum class Tab(val item: () -> Item, val title: String, val searches: Boolean = false) {
        SEARCH({ Items.SPYGLASS }, "stashbook.tab.search", searches = true),
        CATEGORIES({ Items.BOOKSHELF }, "stashbook.tab.categories"),
        CONTAINERS({ Items.CHEST }, "stashbook.tab.containers", searches = true),
        STATISTICS({ Items.WRITABLE_BOOK }, "stashbook.tab.statistics"),
        SETTINGS({ Items.COMPARATOR }, "stashbook.tab.settings"),
    }

    companion object {
        val CONTENTS_BUTTON = Area(206, 190, 86, 17)
        val MARK_BUTTON = Area(296, 190, 86, 17)
        val BACK_BUTTON = Area(206, 10, 16, 17)

        fun tabArea(tab: Tab): Area = BookbinderScreen.tabArea(tab.ordinal)
        fun tabIcon(tab: Tab, active: Boolean): Area = BookbinderScreen.tabIcon(tab.ordinal, active)
    }
}
