package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.client.Settings
import io.github.tinyoverflow.stashbook.client.Sorting
import io.github.tinyoverflow.stashbook.client.skin.Design
import io.github.tinyoverflow.stashbook.client.skin.Skins
import io.github.tinyoverflow.stashbook.core.wrapText
import kotlin.reflect.KMutableProperty0

/** Links die Kategorien, rechts deren Optionen. Jede Änderung wird sofort gespeichert. */
class SettingsPage(private val labels: Labels, val worlds: WorldsPage, private val data: DataPage) {
    enum class Category(val key: String, val y: Int) {
        CAPTURE("stashbook.settings.capture", 47),
        LOOK("stashbook.settings.look", 64),
        MARKING("stashbook.settings.marking", 81),
        WORLDS("stashbook.settings.worlds", 123),
        DATA("stashbook.settings.data", 140),
    }

    var category = Category.CAPTURE
        private set

    fun draw(pen: Pen, delta: Float) {
        val colors = pen.skin.page
        pen.heading(labels.tr("stashbook.tab.settings"), 101)
        section(pen, "stashbook.settings.section.general", 33)
        section(pen, "stashbook.settings.section.stored", 109)
        for (category in Category.entries) {
            val area = area(category)
            if (category == this.category) pen.skin.selection(pen.g, area.x, area.y, area.w, area.h, onList = false)
            pen.text(labels.tr(category.key), area.x + 8, area.y + 4, colors.text, colors.shadow)
        }
        pen.heading(labels.tr(category.key), 294)
        when (category) {
            Category.CAPTURE -> {
                toggle(pen, AUTO_BUTTON, "stashbook.settings.auto", Settings.autoTrack)
                toggle(pen, BOOKMARK_BUTTON, "stashbook.settings.bookmark", Settings.showBookmark)
            }
            Category.LOOK -> drawDesigns(pen)
            Category.MARKING -> {
                toggle(pen, WALLS_BUTTON, "stashbook.settings.walls", Settings.markThroughWalls)
                val range = Settings.sortRange?.let { labels.counted("stashbook.distance", it.toLong()) } ?: labels.tr("stashbook.settings.range.unlimited")
                pen.button(RANGE_BUTTON, labels.tr("stashbook.settings.range", range))
                pen.paragraph(labels.tr("stashbook.settings.range.hint"), 208, RANGE_BUTTON.y + 23, colors.muted)
                val sort = if (Settings.sortAll) "stashbook.settings.sort.all" else "stashbook.settings.sort.best"
                pen.button(SORT_BUTTON, labels.tr("stashbook.settings.sort", labels.tr(sort)))
                pen.paragraph(labels.tr("$sort.hint", Sorting.key.translatedKeyMessage.string), 208, SORT_BUTTON.y + 23, colors.muted)
            }
            Category.WORLDS -> worlds.draw(pen, delta)
            Category.DATA -> data.draw(pen)
        }
    }

    private fun section(pen: Pen, key: String, y: Int) {
        val colors = pen.skin.page
        pen.text(labels.tr(key), 16, y, colors.heading, colors.shadow)
        pen.line(16, y + 10, 172, colors.line)
    }

    /** Schalter mit Erklärung darunter. */
    private fun toggle(pen: Pen, area: Area, key: String, on: Boolean) {
        pen.button(area, labels.tr(key, labels.tr(if (on) "options.on" else "options.off")))
        pen.paragraph(labels.tr("$key.hint"), 208, area.y + 23, pen.skin.page.muted)
    }

    private fun drawDesigns(pen: Pen) {
        val colors = pen.skin.page
        for (design in Design.entries) {
            val area = area(design)
            val key = "stashbook.settings.design.${design.name.lowercase()}"
            if (design == Skins.design) pen.skin.selection(pen.g, area.x, area.y, area.w, area.h, onList = false)
            pen.text(labels.tr(key), area.x + 6, area.y + 4, colors.text, colors.shadow)
            pen.text(labels.tr("$key.hint"), area.x + 6, area.y + 14, colors.muted, colors.shadow)
        }
        if (Skins.design == Design.PACK && Skins.serverOverride) {
            pen.paragraph(labels.tr("stashbook.settings.design.server_override"), 208, 124, colors.heading)
        }
    }

    fun click(x: Double, y: Double): Boolean {
        Category.entries.firstOrNull { area(it).contains(x, y) }?.let {
            open(it)
            return true
        }
        return when (category) {
            Category.CAPTURE -> flip(AUTO_BUTTON, Settings::autoTrack, x, y) || flip(BOOKMARK_BUTTON, Settings::showBookmark, x, y)
            Category.LOOK -> {
                Settings.design = Design.entries.firstOrNull { area(it).contains(x, y) } ?: return false
                Settings.save()
                true
            }
            Category.MARKING -> flip(WALLS_BUTTON, Settings::markThroughWalls, x, y) || switchSorting(x, y) || nextRange(x, y)
            Category.WORLDS -> worlds.click(x, y)
            Category.DATA -> data.click(x, y)
        }
    }

    fun open(category: Category) {
        this.category = category
        worlds.refresh()
        data.refresh()
    }

    private fun flip(area: Area, option: KMutableProperty0<Boolean>, x: Double, y: Double): Boolean {
        if (!area.contains(x, y)) return false
        option.set(!option.get())
        Settings.save()
        return true
    }

    private fun switchSorting(x: Double, y: Double): Boolean =
        flip(SORT_BUTTON, Settings::sortAll, x, y).also { if (it) Sorting.stockChanged() }

    private fun nextRange(x: Double, y: Double): Boolean {
        if (!RANGE_BUTTON.contains(x, y)) return false
        val ranges = Sorting.RANGES
        Settings.sortRange = ranges[(ranges.indexOf(Settings.sortRange) + 1) % ranges.size]
        Settings.save()
        Sorting.stockChanged()
        return true
    }

    companion object {
        val AUTO_BUTTON = Area(206, 32, 176, 17)
        val BOOKMARK_BUTTON = Area(206, 108, 176, 17)
        val WALLS_BUTTON = Area(206, 32, 176, 17)
        val SORT_BUTTON = Area(206, 91, 176, 17)
        val RANGE_BUTTON = Area(206, 150, 176, 17)

        fun area(design: Design) = Area(206, 32 + design.ordinal * 28, 176, 26)
        fun area(category: Category) = Area(14, category.y, 176, 16)
    }
}

/** Überschrift oben auf einer Seite. */
internal fun Pen.heading(text: String, center: Int) {
    textCenter(text, center, 13, skin.page.heading, skin.page.shadow)
    line(center - 61, 23, 122, skin.page.line)
}

internal fun Pen.paragraph(text: String, x: Int, y: Int, color: Int, maxLines: Int = 5) =
    wrapText(text, 172, measure, maxLines).forEachIndexed { i, line -> text(line, x, y + i * 10, color, skin.page.shadow) }
