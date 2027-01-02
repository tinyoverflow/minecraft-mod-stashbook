package me.tinyoverflow.stashbook.client

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.bookbinder.api.Animations
import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.BookGround
import me.tinyoverflow.bookbinder.api.BookIcon
import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.ScrollArea
import me.tinyoverflow.bookbinder.api.Skins
import me.tinyoverflow.bookbinder.api.TabSide
import me.tinyoverflow.bookbinder.api.TextLayout
import me.tinyoverflow.stashbook.client.book.Labels
import me.tinyoverflow.stashbook.core.Label
import me.tinyoverflow.stashbook.mixin.ContainerFrameAccessor
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * Ein Zettel hinter dem rechten Rand einer offenen Kiste. Zu sehen sind nur seine Lesezeichen, eines je Gruppe und eines für alle einzelnen
 * Items. Unter der Maus gleitet er heraus. Ein Klick auf ein Item streicht es aus der Gruppe. Solange [assigning] gilt, öffnet ein Klick auf ein Item das [menu], in dem der Spieler es zuordnet.
 */
class LabelNote internal constructor(private val open: OpenContainer) {
    /** Eine Seite. Ohne [group] stehen darauf die einzelnen Items. */
    private data class Page(val group: String?)

    private class Spot(val area: Area, val click: () -> Unit)

    var assigning = false
        private set
    var menu: LabelMenu? = null
        private set

    private val chosen: List<Label> get() = open.entry?.labels.orEmpty()
    private val contents = HashMap<String, List<ItemStack>>()

    private var page: Page? = null

    /** Wie weit der Zettel draußen ist, von 0 bis 1. */
    private var out = 0.0
    private var wanted = false
    private var leftAt = 0L
    private var lastFrame = 0L

    /** Das oberste sichtbare Lesezeichen. */
    var firstTab = 0
        private set
    private var scroll: ScrollArea? = null
    private var dragged = false
    private var swallowRelease = false

    private var pages: List<Page> = emptyList()
    private var body: Area? = null
    private var crosses: List<Spot> = emptyList()
    private var items: List<Spot> = emptyList()

    /** Die sichtbaren Lesezeichen von oben nach unten. */
    var tabs: List<Area> = emptyList()
        private set

    /** Die Kreuze auf der offenen Seite. */
    val removers: List<Area> get() = crosses.map { it.area }

    /** Die sichtbaren Items einer Gruppe, die sich einzeln ausschließen lassen. */
    val members: List<Area> get() = items.map { it.area }
    val isOpen: Boolean get() = out > 0

    fun toggle() {
        assigning = !assigning
        menu = null
    }

    /** Ein Schritt zurück. `false`, wenn nichts offen war. */
    fun back(): Boolean {
        if (menu != null) menu = null
        else if (assigning) assigning = false
        else return false
        return true
    }

    /** Wer eine Kiste beschriftet, will sie auch im Buch haben. */
    private fun add(label: Label) {
        if (!open.tracked) ContainerWatch.track(open)
        change(chosen + label)
    }

    private fun change(labels: List<Label>) {
        val entry = open.entry ?: return
        open.stash.label(entry.id, labels)
        Session.changed(open.stash)
    }

    /** Ob hier etwas über der Kiste liegt. Die Plätze darunter dürfen dann nicht auf die Maus reagieren. */
    fun covers(x: Double, y: Double): Boolean = menu?.area?.contains(x, y) == true || body?.contains(x, y) == true || tabs.any { it.contains(x, y) }

    /** `true`, wenn der Klick damit verbraucht ist. */
    fun clicked(event: MouseButtonEvent): Boolean {
        swallowRelease = handle(event)
        return swallowRelease
    }

    fun released(): Boolean {
        dragged = false
        scroll?.release()
        return swallowRelease.also { swallowRelease = false }
    }

    private fun handle(event: MouseButtonEvent): Boolean {
        val left = event.button() == InputConstants.MOUSE_BUTTON_LEFT
        val x = event.x()
        val y = event.y()
        menu?.takeIf { it.area.contains(x, y) }?.let { menu ->
            val label = menu.labelAt(x, y)
            if (!left || label == null) return true
            if (chosen.any(label::isSame)) change(chosen.filterNot(label::isSame)) else add(label)
            this.menu = null
            sound()
            return true
        }
        if (covers(x, y)) {
            if (!left) return true
            if (isOpen && scroll?.grab(x, y) == true) dragged = true
            else (crosses + items).firstOrNull { it.area.contains(x, y) }?.let {
                it.click()
                sound()
            }
            return true
        }
        if (!assigning || !left || !open.screen.menu.carried.isEmpty) return false
        val frame = open.screen as ContainerFrameAccessor
        val slot = frame.hoveredSlot?.takeUnless { it.item.isEmpty }
        if (slot == null) {
            val wasOpen = menu != null
            menu = null
            return wasOpen
        }
        menu = LabelMenu(slot.item.copy(), slot.x, slot.y)
        sound()
        return true
    }

    private fun sound() = Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f))

    /** Über den Lesezeichen bewegt das Mausrad die Lesezeichen, über der Seite ihren Inhalt. */
    fun scrolled(x: Double, y: Double, amount: Double): Boolean {
        if (!covers(x, y)) return false
        if (tabs.any { it.contains(x, y) }) firstTab -= amount.compareTo(0.0)
        else if (body?.contains(x, y) == true) scroll?.scrollBy(-amount * CELL)
        return true
    }

    fun draw(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        val client = Minecraft.getInstance()
        val frame = open.screen as ContainerFrameAccessor
        val labels = Labels(client, emptyList(), open.stash::worldName)
        val pen = Pen(g, client.font, Skins.active(), mouseX.toDouble(), mouseY.toDouble())
        g.nextStratum()
        drawNote(pen, client, frame, labels)
        if (assigning && menu == null && !isOpen) hint(pen, labels, frame)
        menu?.let {
            g.nextStratum()
            it.draw(pen, labels, chosen, frame.leftPos, frame.topPos, open.screen.width, open.screen.height)
        }
    }

    /** Ein Streifen Papier über der Kiste sagt, was ein Klick jetzt tut. */
    private fun hint(pen: Pen, labels: Labels, frame: ContainerFrameAccessor) {
        val text = TextLayout.fit(labels.tr("stashbook.label.hint"), open.screen.width - 20, pen::measure)
        val w = pen.measure(text) + 12
        val x = frame.leftPos + (frame.imageWidth - w) / 2
        val y = (frame.topPos - HINT).coerceAtLeast(1)
        val colors = pen.skin.page
        val draw = Runnable {
            pen.skin.note(pen.graphics, x, y, w, HINT + 4, 1)
            pen.text(text, x + 6, y + 4, colors.text, colors.shadow)
        }
        // Der Streifen steckt hinter der Kiste, solange über ihr genug Platz ist.
        if (y + HINT == frame.topPos) pen.clip(Area(x - 4, y - 2, w + 8, HINT + 2), draw) else draw.run()
    }

    private fun drawNote(pen: Pen, client: Minecraft, frame: ContainerFrameAccessor, labels: Labels) {
        val g = pen.graphics
        pages = chosen.let { all -> (if (all.any { it is Label.Single }) listOf(Page(null)) else emptyList()) + all.filterIsInstance<Label.Group>().map { Page(it.id) } }
        if (pages.isEmpty()) return forget()
        val edge = frame.leftPos + frame.imageWidth
        // In kleinen Fenstern legt sich der Zettel ein Stück über die Kiste.
        val noteLeft = edge.coerceAtMost(open.screen.width - WIDTH - TAB_WIDTH - 1)
        val height = frame.imageHeight.coerceAtMost(HEIGHT)
        val fitting = ((frame.imageHeight - 2 * TABS_TOP) / TAB_HEIGHT).coerceAtLeast(1)
        firstTab = firstTab.coerceIn(0, maxOf(0, pages.size - fitting))
        val shown = pages.subList(firstTab, minOf(pages.size, firstTab + fitting))
        val tabsTop = frame.topPos + TABS_TOP

        // Erst nach den Lesezeichen vom letzten Bild fragen, sie wandern beim Öffnen mit.
        val now = System.currentTimeMillis()
        val pointed = if (menu == null) tabs.indexOfFirst(pen::hovers) else -1
        val inside = menu == null && (dragged || wanted && Area(noteLeft, frame.topPos + NOTE_TOP, WIDTH, height).let(pen::hovers))
        shown.getOrNull(pointed)?.let { if (it != page) turnTo(it) }
        if (pointed >= 0 || inside) {
            wanted = true
            leftAt = now
        } else if (menu != null || now - leftAt > STAY_MILLIS) wanted = false
        if (page !in pages) page?.let { turnTo(shown.first()) }

        val step = if (Animations.areEnabled()) (now - lastFrame).coerceAtMost(100) / SLIDE_MILLIS else 1.0
        lastFrame = now
        out = if (wanted) (out + step).coerceAtMost(1.0) else (out - step).coerceAtLeast(0.0)
        val eased = out * out * (3 - 2 * out)
        val left = (edge + (noteLeft - edge) * eased).toInt()
        val right = left + (WIDTH * eased).toInt()
        body = if (out > 0) Area(left, frame.topPos + NOTE_TOP, right - left, height) else null
        tabs = shown.indices.map { Area(right, tabsTop + it * TAB_HEIGHT, TAB_WIDTH, TAB_HEIGHT) }

        pen.ground = BookGround.NOTE
        val marks = ArrayList<Spot>()
        val cells = ArrayList<Spot>()
        // Was noch hinter der Kiste steckt, bleibt verborgen.
        pen.clip(Area(left, 0, open.screen.width - left, open.screen.height)) {
            for ((index, page) in shown.withIndex()) tab(pen, labels, page, right, tabs[index].y, out > 0 && page == this.page)
            more(pen, right, tabsTop, shown.size)
            page?.takeIf { out > 0 }?.let { page(pen, labels, it, Area(right - WIDTH, frame.topPos + NOTE_TOP, WIDTH, height), marks, cells) }
        }
        crosses = marks
        items = cells
        pen.tooltip?.let { lines ->
            // Minecraft hat seine Tooltips zu diesem Zeitpunkt schon gezeichnet, ein angemeldeter käme nie an die Reihe.
            g.nextStratum()
            val parts = lines.map { ClientTooltipComponent.create(it.visualOrderText) }
            g.tooltip(client.font, parts, pen.mouseX.toInt(), pen.mouseY.toInt(), DefaultTooltipPositioner.INSTANCE, null, false)
        }
    }

    private fun forget() {
        page = null
        out = 0.0
        wanted = false
        body = null
        tabs = emptyList()
        crosses = emptyList()
        items = emptyList()
    }

    private fun turnTo(page: Page) {
        this.page = page
        scroll?.reset()
    }

    private fun tab(pen: Pen, labels: Labels, page: Page, edge: Int, y: Int, active: Boolean) {
        pen.skin.tab(pen.graphics, if (active) edge else edge - TAB_INSET, y, TabSide.RIGHT, active)
        pen.graphics.fakeItem(page.group?.let(ItemGroups::icon) ?: BUNDLE, edge + if (active) 4 else 3, y + (TAB_HEIGHT - 16) / 2)
    }

    /** Pfeile mit der Anzahl der Lesezeichen, die gerade keinen Platz haben. */
    private fun more(pen: Pen, edge: Int, top: Int, shown: Int) {
        val below = pages.size - firstTab - shown
        fun arrow(icon: BookIcon, count: Int, y: Int) {
            if (count <= 0) return
            val x = edge + 4
            pen.icon(icon, x, y + 2, MORE)
            pen.text("$count", x + 8, y, MORE, true)
        }
        arrow(BookIcon.UP, firstTab, top - 9)
        arrow(BookIcon.ARROW, below, top + shown * TAB_HEIGHT + 2)
    }

    private fun page(pen: Pen, labels: Labels, page: Page, area: Area, marks: MutableList<Spot>, cells: MutableList<Spot>) {
        val g = pen.graphics
        val skin = pen.skin
        val colors = skin.page
        skin.note(g, area.x, area.y, area.w, area.h, 1)

        val x = area.x + PAD
        val right = x + COLUMNS * CELL
        val group = page.group?.let { id -> chosen.firstNotNullOfOrNull { label -> (label as? Label.Group)?.takeIf { it.id == id } } }
        val singles = chosen.filterIsInstance<Label.Single>()
        val stacks = group?.let { contents.getOrPut(it.id) { ItemGroups.items(it.id) } } ?: singles.map(labels::icon)
        val title = group?.let(labels::label) ?: labels.tr("stashbook.label.singles")
        val room = right - x - if (group == null) 0 else 12
        val fitted = TextLayout.fit(title, room, pen::measure)
        pen.text(fitted, x, area.y + 8, colors.heading, colors.shadow)
        if (fitted != title && pen.hovers(Area(x, area.y + 6, room, 11))) pen.tooltip = listOf(Component.literal(title))
        if (group != null) {
            val corner = Area(right - 10, area.y + 4, 14, 14)
            val hovered = pen.hovers(corner)
            pen.icon(BookIcon.CROSS, corner.x + 4, corner.y + 5, if (hovered) skin.no else colors.muted)
            if (hovered) pen.tooltip = listOf(Component.translatable("stashbook.label.remove"))
            marks += Spot(corner) { change(chosen - group) }
        }
        pen.line(x, area.y + 18, right - x, colors.line)

        val footer = area.y + area.h - 14
        val kept = stacks.count { group == null || !it.isIn(group.without) }
        val total = if (kept == stacks.size) labels.counted("stashbook.items", kept.toLong()) else labels.tr("stashbook.label.partly", kept, stacks.size)
        pen.text(total, x, footer, colors.muted, colors.shadow)
        val view = Area(x, area.y + 21, COLUMNS * CELL, footer - 4 - area.y - 21)
        val scroll = scroll ?: ScrollArea(view, right + 2).also { scroll = it }
        scroll.view = view
        scroll.content = (stacks.size + COLUMNS - 1) / COLUMNS * CELL
        if (dragged) scroll.drag(pen.mouseY)
        val top = view.y - scroll.offset
        scroll.draw(pen) {
            val seen = stacks.indices.map { it to Area(x + it % COLUMNS * CELL, top + it / COLUMNS * CELL, CELL, CELL) }
                .filter { (_, cell) -> cell.y < view.y + view.h && cell.y + CELL > view.y }
            for ((index, cell) in seen) {
                if (pen.hovers(cell)) g.fill(cell.x, cell.y, cell.x + CELL, cell.y + CELL, skin.hover)
                g.fakeItem(stacks[index], cell.x + 1, cell.y + 1)
            }
            // Alles Weitere liegt auf den Items.
            g.nextStratum()
            for ((index, cell) in seen) {
                val stack = stacks[index]
                val hovered = pen.hovers(cell)
                if (group == null) {
                    if (hovered) single(pen, labels, singles[index], stack, cell, marks)
                    continue
                }
                val excluded = stack.isIn(group.without)
                if (excluded) strike(pen, cell)
                if (hovered) {
                    val hint = Component.translatable(if (excluded) "stashbook.label.excluded" else "stashbook.label.exclude").withStyle(ChatFormatting.GRAY)
                    pen.tooltip = labels.tooltip(stack, ItemTraits.key(stack)) + hint
                }
                val from = maxOf(cell.y, view.y)
                cells += Spot(Area(cell.x, from, CELL, minOf(cell.y + CELL, view.y + view.h) - from)) { exclude(group, stack) }
            }
        }
    }

    private fun single(pen: Pen, labels: Labels, label: Label.Single, stack: ItemStack, cell: Area, marks: MutableList<Spot>) {
        val corner = Area(cell.x + CELL - 9, cell.y, 9, 9)
        pen.graphics.fill(corner.x, corner.y, corner.x + 9, corner.y + 9, pen.skin.no)
        pen.icon(BookIcon.CROSS, corner.x + 2, corner.y + 2, -1)
        pen.tooltip = if (pen.hovers(corner)) listOf(Component.translatable("stashbook.label.remove")) else labels.tooltip(stack, label.item)
        marks += Spot(corner) { change(chosen - label) }
    }

    private fun exclude(group: Label.Group, stack: ItemStack) =
        change(chosen.map { if (it.isSame(group)) group.toggle(ItemTraits.key(stack).id) else it })

    private fun ItemStack.isIn(ids: Set<String>) = ids.isNotEmpty() && ItemTraits.key(this).id in ids

    /** Verblasst und mit einem Strich durchgestrichen, wie auf einer Einkaufsliste. */
    private fun strike(pen: Pen, cell: Area) {
        pen.skin.cover(pen.graphics, cell.x + 1, cell.y + 1, CELL - 2, CELL - 2, BookGround.NOTE, FADED)
        for (step in 0 until STROKE) {
            val x = cell.x + 2 + step
            val y = cell.y + CELL - 4 - step
            pen.graphics.fill(x, y, x + 1, y + 2, pen.skin.no)
        }
    }

    private companion object {
        const val COLUMNS = 5
        const val CELL = 18
        const val PAD = 8

        /** Rechts bleibt Platz für die Scrollleiste. */
        const val WIDTH = PAD + COLUMNS * CELL + 10
        const val HEIGHT = 156
        const val NOTE_TOP = 5
        const val TAB_WIDTH = 25
        const val TAB_HEIGHT = 26
        const val TABS_TOP = 5
        const val TAB_INSET = 3
        const val HINT = 15
        const val SLIDE_MILLIS = 140.0

        /** So lange bleibt der Zettel noch draußen, wenn die Maus ihn kurz verlässt. */
        const val STAY_MILLIS = 200L
        const val MORE = 0xffe9d6a6.toInt()

        /** Wie viel Papier ein ausgeschlossenes Item überdeckt. */
        const val FADED = .6
        const val STROKE = 14
        val BUNDLE by lazy { ItemStack(Items.BUNDLE) }
    }
}
