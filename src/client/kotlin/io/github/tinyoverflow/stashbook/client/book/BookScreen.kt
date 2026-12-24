package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.client.skin.Design
import io.github.tinyoverflow.stashbook.client.skin.Skins
import io.github.tinyoverflow.stashbook.core.BlockPoint
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.StoredContainer
import io.github.tinyoverflow.stashbook.core.WorldKey
import io.github.tinyoverflow.stashbook.core.bookScale
import io.github.tinyoverflow.stashbook.core.locate
import io.github.tinyoverflow.stashbook.core.matching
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
    private var stock: List<StoredContainer>,
    private val world: WorldKey,
    player: BlockPoint,
    private val onRemove: (StoredContainer) -> Unit = {},
) : Screen(Component.translatable("stashbook.title")) {

    private val labels = Labels(Minecraft.getInstance(), stock)
    private var all = totals(stock, world.server)
    private val search = SearchPage(labels, all) { locate(stock, it, world, player) }
    private var contents: ContentsPage? = null
    private val settings = SettingsPage(labels)
    private var tab = Tab.SEARCH
    private lateinit var input: EditBox

    private var scale = 1f
    private var originX = 0f
    private var originY = 0f

    val isEmpty get() = all.isEmpty()
    val query get() = search.query
    val results get() = search.results
    val selected get() = search.selected?.item
    val groups get() = search.groups
    val opened: StoredContainer? get() = contents?.container
    fun openedStack(slot: Int): ItemStack? = contents?.stack(slot)
    fun nameOf(item: ItemKey): String = labels.name(item)
    val leftScroll get() = search.leftScroll
    val rightScroll get() = search.rightScroll

    override fun init() {
        scale = bookScale(width, height, TOTAL_WIDTH, HEIGHT)
        originX = wholePixel((width - TOTAL_WIDTH * scale) / 2 + TABS_WIDTH * scale)
        originY = wholePixel((height - HEIGHT * scale) / 2)

        val typed = if (::input.isInitialized) input.value else ""
        val x = 20 + font.width(labels.tr("stashbook.search.label"))
        input = EditBox(font, x, 31, 188 - x, 10, Component.translatable("stashbook.search.label"))
        input.isBordered = false
        input.setTextShadow(false)
        input.setMaxLength(64)
        input.value = typed
        input.setResponder(::onQuery)
        input.visible = tab == Tab.SEARCH
        addWidget(input)
    }

    /** Auf halben Bildschirmpixeln zeigen gekachelte Texturen an jeder Kachelgrenze eine Linie. */
    private fun wholePixel(value: Float): Float {
        val guiScale = minecraft.window.guiScale
        return Math.round(value * guiScale).toFloat() / guiScale
    }

    override fun setInitialFocus() {
        if (tab == Tab.SEARCH) setInitialFocus(input)
    }

    override fun removed() {
        input.isFocused = false
        super.removed()
    }

    override fun isPauseScreen() = false

    private fun onQuery(text: String) {
        if (text == search.query) return
        search(text)
    }

    fun search(text: String) {
        contents = null
        search.search(text, all.matching(text, labels::name))
    }

    private fun remove(container: StoredContainer) {
        onRemove(container)
        stock = stock - container
        all = totals(stock, world.server)
        contents = null
        search.refresh(all.matching(search.query, labels::name))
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
            settings.draw(pen)
        } else {
            drawSearchField(pen, delta)
            if (isEmpty) drawEmptyHint(pen) else search.drawLeft(pen)
            contents?.draw(pen) ?: search.drawRight(pen)
        }
        pose.popMatrix()
        pen.tooltip?.let { g.setTooltipForNextFrame(font, it, Optional.empty(), mouseX, mouseY) }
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
            val area = tabArea(tab.ordinal)
            val active = tab == this.tab
            val x = area.x + if (active) 0 else TAB_INSET
            val icon = tabIcon(tab.ordinal, active)
            pen.skin.tab(pen.g, x, area.y, active)
            pen.g.fakeItem(tab.icon, icon.x, icon.y)
            if (pen.hovers(area)) {
                pen.tooltip = listOfNotNull(
                    Component.translatable(tab.title),
                    if (tab.ready) null else Component.translatable("stashbook.later").withColor(0xaaaaaa),
                )
            }
        }
    }

    private fun drawSearchField(pen: Pen, delta: Float) {
        val skin = pen.skin
        val colors = skin.page
        pen.textCenter(title.string, 101, 13, colors.heading, colors.shadow)
        pen.line(40, 23, 122, colors.line)
        pen.text(labels.tr("stashbook.search.label"), 16, 31, colors.muted, colors.shadow)
        skin.searchField(pen.g, input.x - 2, 28, 190 - input.x, 14)
        input.setTextColor(skin.field.color)
        input.setTextShadow(skin.field.shadow)
        if (input.value.isEmpty()) pen.text(labels.tr("stashbook.search.hint"), input.x + 4, input.y, skin.fieldHint)
        input.extractRenderState(pen.g, pen.mouseX.toInt(), pen.mouseY.toInt(), delta)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val x = bookX(event.x())
        val y = bookY(event.y())
        if (event.button() != LEFT_BUTTON) return false
        Tab.entries.firstOrNull { it.ready && tabArea(it.ordinal).contains(x, y) }?.let {
            open(it)
            clickSound()
            return true
        }
        if (tab == Tab.SETTINGS) return settings.click(x, y).also { if (it) clickSound() }
        if (input.isMouseOver(x, y)) return input.mouseClicked(MouseButtonEvent(x, y, event.buttonInfo()), doubleClick)
        if (leftScroll.grab(x, y) || contents == null && rightScroll.grab(x, y)) return true
        return clickPages(x, y).also { if (it) clickSound() }
    }

    private fun open(next: Tab) {
        tab = next
        input.visible = next == Tab.SEARCH
        if (next == Tab.SEARCH) setFocused(input) else clearFocus()
    }

    private fun clickPages(x: Double, y: Double): Boolean {
        if (search.clickLeft(x, y)) {
            contents = null
            return true
        }
        contents?.let { page ->
            if (page.clickRemove(x, y)) {
                if (page.removeConfirmed) remove(page.container)
                return true
            }
            if (!BACK_BUTTON.contains(x, y)) return false
            contents = null
            return true
        }
        val hit = search.hit
        val item = selected
        if (hit != null && item != null && CONTENTS_BUTTON.contains(x, y)) {
            contents = ContentsPage(labels, hit, item)
            return true
        }
        return search.clickRight(x, y)
    }

    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        val y = bookY(event.y())
        return leftScroll.drag(y) || rightScroll.drag(y)
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        leftScroll.release()
        rightScroll.release()
        return super.mouseReleased(event)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontal: Double, vertical: Double): Boolean {
        if (tab != Tab.SEARCH) return false
        val x = bookX(mouseX)
        val area = if (x < PAGE_FOLD) leftScroll else if (contents == null) rightScroll else return false
        area.offset -= (vertical * SCROLL_STEP).toInt()
        return true
    }

    private fun clickSound() =
        minecraft.soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f))

    private enum class Tab(item: () -> Item, val title: String, val ready: Boolean) {
        SEARCH({ Items.SPYGLASS }, "stashbook.tab.search", ready = true),
        CONTAINERS({ Items.CHEST }, "stashbook.tab.containers", ready = false),
        SETTINGS({ Items.COMPARATOR }, "stashbook.tab.settings", ready = true);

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

        fun tabArea(index: Int) = Area(-25, 16 + index * 30, 25, 26)

        /** Mittig im sichtbaren Teil des Reiters. Inaktive Reiter stecken tiefer im Buch. */
        fun tabIcon(index: Int, active: Boolean): Area {
            val tab = tabArea(index)
            val hidden = if (active) 0 else TAB_INSET
            return Area(tab.x + hidden + (tab.w - hidden - 16) / 2, tab.y + 5, 16, 16)
        }
        fun designArea(design: Design) = SettingsPage.area(design)
    }
}
