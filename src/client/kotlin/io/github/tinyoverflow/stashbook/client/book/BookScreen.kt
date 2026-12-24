package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.client.BookHost
import io.github.tinyoverflow.stashbook.client.Marker
import io.github.tinyoverflow.stashbook.client.NoHost
import io.github.tinyoverflow.stashbook.client.skin.Skins
import io.github.tinyoverflow.stashbook.core.BlockPoint
import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.Stash
import io.github.tinyoverflow.stashbook.core.StoredContainer
import io.github.tinyoverflow.stashbook.core.WorldKey
import io.github.tinyoverflow.stashbook.core.bookScale
import io.github.tinyoverflow.stashbook.core.locate
import io.github.tinyoverflow.stashbook.core.matching
import io.github.tinyoverflow.stashbook.core.overview
import io.github.tinyoverflow.stashbook.core.totals
import io.github.tinyoverflow.stashbook.core.wrapText
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import java.util.Optional

/**
 * Das aufgeschlagene Buch. Alle Seiten rechnen in Buchkoordinaten mit dem Ursprung oben links am Einband.
 * Auf kleinen Bildschirmen wird es verkleinert, Maus und Zeichnung nutzen dieselbe Umrechnung.
 */
class BookScreen(
    private val stash: Stash,
    private val world: WorldKey,
    private val player: BlockPoint,
    private val host: BookHost = NoHost,
) : Screen(Component.translatable("stashbook.title")) {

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
    private val contents get() = if (tab == Tab.CONTAINERS) containers.contents else found

    /** Fundorte auf der rechten Seite, verdeckt von [contents]. */
    private val places: PlacesPage?
        get() = when (tab) {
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
    private var tab = Tab.SEARCH
    private lateinit var input: EditBox

    /** Textfeld, in dem die Maustaste gedrückt wurde. Ziehen wählt darin Text aus, auch neben dem Feld. */
    private var marking: EditBox? = null

    /** Behälterzeile des letzten Klicks. */
    private var lastRow: Hit? = null

    private var scale = 1f
    private var originX = 0f
    private var originY = 0f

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

    override fun init() {
        scale = bookScale(width, height, TOTAL_WIDTH, HEIGHT)
        originX = wholePixel((width - TOTAL_WIDTH * scale) / 2 + TABS_WIDTH * scale)
        originY = wholePixel((height - HEIGHT * scale) / 2)

        val x = 20 + font.width(labels.tr("stashbook.search.label"))
        input = EditBox(font, x, 31, 188 - x, 10, Component.translatable("stashbook.search.label"))
        input.isBordered = false
        input.setTextShadow(false)
        input.setMaxLength(64)
        input.value = typed
        input.setResponder(::onQuery)
        addWidget(input)
        addWidget(settings.worlds.createField(font))
        showFields()
    }

    /** Auf halben Bildschirmpixeln zeigen gekachelte Texturen an jeder Kachelgrenze eine Linie. */
    private fun wholePixel(value: Float): Float {
        val guiScale = minecraft.window.guiScale
        return Math.round(value * guiScale).toFloat() / guiScale
    }

    override fun setInitialFocus() {
        if (tab.searches) setInitialFocus(input)
    }

    override fun removed() {
        input.isFocused = false
        super.removed()
    }

    override fun isPauseScreen() = false

    private val typed get() = if (tab == Tab.CONTAINERS) containers.query else search.query

    private fun onQuery(text: String) {
        if (text == typed) return
        if (tab == Tab.CONTAINERS) containers.search(text) else search(text)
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
    private fun showOverviews() = when (tab) {
        Tab.CATEGORIES -> categories.show(all)
        Tab.STATISTICS -> statistics.show(all, overview(stock, world, player) { true }.flatMap { it.hits })
        else -> Unit
    }

    fun toScreen(x: Double, y: Double): Pair<Double, Double> = originX + x * scale to originY + y * scale
    private fun bookX(x: Double) = (x - originX) / scale
    private fun bookY(y: Double) = (y - originY) / scale

    override fun extractRenderState(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        val skin = Skins.active()
        val pen = Pen(g, font, skin, bookX(mouseX.toDouble()), bookY(mouseY.toDouble()))
        val pose = g.pose()
        pose.pushMatrix()
        pose.translate(originX, originY)
        pose.scale(scale, scale)
        drawTabs(pen)
        skin.background(g, 0, 0)
        if (tab == Tab.SETTINGS) {
            settings.draw(pen, delta)
        } else {
            if (tab.searches) drawSearchField(pen, delta) else pen.heading(labels.tr(tab.title), 101)
            if (isEmpty) drawEmptyHint(pen) else drawPages(pen)
        }
        pose.popMatrix()
        pen.tooltip?.let { g.setTooltipForNextFrame(font, it, Optional.empty(), mouseX, mouseY) }
    }

    private fun drawPages(pen: Pen) {
        when (tab) {
            Tab.SEARCH -> search.drawLeft(pen)
            Tab.CATEGORIES -> categories.drawLeft(pen)
            Tab.CONTAINERS -> containers.drawLeft(pen)
            Tab.STATISTICS -> statistics.drawLeft(pen)
            Tab.SETTINGS -> Unit
        }
        contents?.let { return it.draw(pen) }
        places?.let { return it.draw(pen) }
        when (tab) {
            Tab.CATEGORIES -> categories.drawRight(pen)
            Tab.STATISTICS -> statistics.drawRight(pen)
            else -> Unit
        }
    }

    private fun drawEmptyHint(pen: Pen) {
        val colors = pen.skin.page
        pen.textCenter(labels.tr("stashbook.empty.title"), 102, 80, colors.heading, colors.shadow)
        wrapText(labels.tr("stashbook.empty.hint"), 160, pen.measure, maxLines = 5).forEachIndexed { i, line ->
            pen.textCenter(line, 102, 96 + i * 10, colors.muted, colors.shadow)
        }
    }

    private fun drawTabs(pen: Pen) {
        for (tab in Tab.entries) {
            val area = tabArea(tab)
            val active = tab == this.tab
            val x = area.x + if (active) 0 else TAB_INSET
            val icon = tabIcon(tab, active)
            pen.skin.tab(pen.g, x, area.y, active)
            pen.g.fakeItem(tab.icon, icon.x, icon.y)
            if (pen.hovers(area)) {
                pen.tooltip = listOf(Component.translatable(tab.title))
            }
        }
    }

    private fun drawSearchField(pen: Pen, delta: Float) {
        val skin = pen.skin
        val colors = skin.page
        pen.textCenter(if (tab == Tab.CONTAINERS) labels.tr(tab.title) else title.string, 101, 13, colors.heading, colors.shadow)
        pen.line(40, 23, 122, colors.line)
        pen.text(labels.tr("stashbook.search.label"), 16, 31, colors.muted, colors.shadow)
        skin.searchField(pen.g, input.x - 2, 28, 190 - input.x, 14)
        input.setTextColor(skin.field.color)
        input.setTextShadow(skin.field.shadow)
        if (input.value.isEmpty()) pen.text(labels.tr(if (tab == Tab.CONTAINERS) "stashbook.containers.hint" else "stashbook.search.hint"), input.x + 4, input.y, skin.fieldHint)
        input.extractRenderState(pen.g, pen.mouseX.toInt(), pen.mouseY.toInt(), delta)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val x = bookX(event.x())
        val y = bookY(event.y())
        if (event.button() != LEFT_BUTTON) return false
        Tab.entries.firstOrNull { tabArea(it).contains(x, y) }?.let {
            open(it)
            clickSound()
            return true
        }
        if (tab == Tab.SETTINGS) return clickSettings(x, y, event, doubleClick)
        if (tab.searches && input.isMouseOver(x, y)) return clickField(input, x, y, event, doubleClick)
        if (scrolls.any { it.grab(x, y) }) return true
        // Zweimal schnell geklickt zählt nur auf derselben Zeile als Doppelklick.
        val before = lastRow.takeIf { doubleClick }
        lastRow = null
        val clicked = clickPages(x, y)
        if (clicked) clickSound()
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

    private fun open(next: Tab) {
        tab = next
        found = null
        showFields()
        if (next == Tab.SETTINGS) {
            settings.open(settings.category)
            return clearFocus()
        }
        if (staleNames) refresh() else showOverviews()
        if (!next.searches) return clearFocus()
        input.value = typed
        setFocused(input)
    }

    /** Verdeckte Felder dürfen weder Eingaben noch den Fokus bekommen. */
    private fun showFields() {
        input.visible = tab.searches
        settings.worlds.field.visible = tab == Tab.SETTINGS && settings.category == SettingsPage.Category.WORLDS
    }

    private fun clickSettings(x: Double, y: Double, event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (scrolls.any { it.grab(x, y) }) return true
        val field = settings.worlds.field
        if (field.visible && WorldsPage.NAME_FIELD.contains(x, y)) {
            return clickField(field, x, y.coerceIn(field.y.toDouble(), field.bottom - 1.0), event, doubleClick)
        }
        clearFocus()
        val hit = settings.click(x, y)
        showFields()
        if (hit) clickSound()
        return hit
    }

    private fun clickField(field: EditBox, x: Double, y: Double, event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        setFocused(field)
        marking = field
        return field.mouseClicked(MouseButtonEvent(x, y, event.buttonInfo()), doubleClick)
    }

    /** Alles, was auf der offenen Seite gerade scrollt. */
    private val scrolls: List<ScrollArea>
        get() = when (tab) {
            Tab.SEARCH -> listOfNotNull(leftScroll, places?.scroll.takeIf { found == null })
            Tab.CATEGORIES -> listOfNotNull(categories.leftScroll, (places?.scroll ?: categories.rightScroll).takeIf { found == null })
            Tab.STATISTICS -> listOfNotNull(places?.scroll.takeIf { found == null })
            Tab.CONTAINERS -> listOf(containers.scroll)
            Tab.SETTINGS -> if (settings.category == SettingsPage.Category.WORLDS) listOf(settings.worlds.scroll) else emptyList()
        }

    private fun clickPages(x: Double, y: Double): Boolean = clickLeft(x, y) || clickRight(x, y)

    private fun clickLeft(x: Double, y: Double): Boolean {
        val hit = when (tab) {
            Tab.SEARCH -> search.clickLeft(x, y)
            Tab.CATEGORIES -> categories.clickLeft(x, y)
            Tab.STATISTICS -> statistics.clickLeft(x, y)
            Tab.CONTAINERS -> {
                lastRow = containers.clickLeft(x, y)
                lastRow != null
            }
            Tab.SETTINGS -> false
        }
        if (hit) found = null
        return hit
    }

    private fun clickRight(x: Double, y: Double): Boolean {
        contents?.let { return clickContents(it, x, y) }
        places?.let { return clickPlaces(it, x, y) }
        return when (tab) {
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

    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        val y = bookY(event.y())
        marking?.let { return it.mouseDragged(MouseButtonEvent(bookX(event.x()), y, event.buttonInfo()), dx / scale, dy / scale) }
        return scrolls.any { it.drag(y) }
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        marking = null
        scrolls.forEach { it.release() }
        return super.mouseReleased(event)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontal: Double, vertical: Double): Boolean {
        val left = bookX(mouseX) < PAGE_FOLD
        val area = scrolls.firstOrNull { (it.view.x < PAGE_FOLD) == left } ?: return false
        area.offset -= (vertical * SCROLL_STEP).toInt()
        return true
    }

    private fun clickSound() =
        minecraft.soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f))

    /** [searches]: Die Seite hat ein Suchfeld. */
    enum class Tab(item: () -> Item, val title: String, val searches: Boolean = false) {
        SEARCH({ Items.SPYGLASS }, "stashbook.tab.search", searches = true),
        CATEGORIES({ Items.BOOKSHELF }, "stashbook.tab.categories"),
        CONTAINERS({ Items.CHEST }, "stashbook.tab.containers", searches = true),
        STATISTICS({ Items.WRITABLE_BOOK }, "stashbook.tab.statistics"),
        SETTINGS({ Items.COMPARATOR }, "stashbook.tab.settings");

        val icon: ItemStack by lazy { ItemStack(item()) }
    }

    companion object {
        const val WIDTH = 396
        const val HEIGHT = 220
        private const val TABS_WIDTH = 26
        private const val TAB_INSET = 3
        private const val TOTAL_WIDTH = WIDTH + TABS_WIDTH
        private const val PAGE_FOLD = 198
        private const val SCROLL_STEP = 22
        private const val LEFT_BUTTON = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT

        val CONTENTS_BUTTON = Area(206, 190, 86, 17)
        val MARK_BUTTON = Area(296, 190, 86, 17)
        val BACK_BUTTON = Area(206, 10, 16, 17)

        fun tabArea(tab: Tab) = Area(-25, 16 + tab.ordinal * 30, 25, 26)

        /** Mittig im sichtbaren Teil des Reiters. Inaktive Reiter stecken tiefer im Buch. */
        fun tabIcon(tab: Tab, active: Boolean): Area {
            val area = tabArea(tab)
            val hidden = if (active) 0 else TAB_INSET
            return Area(area.x + hidden + (area.w - hidden - 16) / 2, area.y + 5, 16, 16)
        }
    }
}
