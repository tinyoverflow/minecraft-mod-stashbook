package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.Design
import me.tinyoverflow.bookbinder.api.Skins
import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.Settings
import me.tinyoverflow.stashbook.client.Sorting
import me.tinyoverflow.stashbook.client.StashbookClient
import net.minecraft.client.resources.language.I18n

/** Hinter `settings.xml` mit den Kategorien links und den Seiten mit den Optionen rechts. Jede Änderung wird sofort gespeichert. */
class SettingsPage(private val labels: Labels, val worlds: WorldsPage, private val data: DataPage) {
    enum class Category(private val key: String, private val sectionKey: String) {
        CAPTURE("capture", "general"),
        LOOK("look", "general"),
        MARKING("marking", "general"),
        WORLDS("worlds", "stored"),
        DATA("data", "stored");

        val title: String get() = I18n.get("stashbook.settings.$key")
        val section: String get() = I18n.get("stashbook.settings.section.$sectionKey")
    }

    class Look(val design: Design) {
        private val key = "stashbook.settings.design.${design.name.lowercase()}"
        val title: String get() = I18n.get(key)
        val hint: String get() = I18n.get("$key.hint")
    }

    /** `null` ist unbegrenzt. */
    class Range(val blocks: Int?, val name: String)

    val categories: List<Category> = Category.entries
    var category: Category = Category.CAPTURE
        set(value) {
            field = value
            refresh()
        }

    var autoTrack: Boolean
        get() = Settings.autoTrack
        set(value) = save { Settings.autoTrack = value }
    var showBookmark: Boolean
        get() = Settings.showBookmark
        set(value) = save { Settings.showBookmark = value }

    val looks: List<Look> = Design.entries.map(::Look)
    var look: Look
        get() = looks.first { it.design == Skins.getDesign() }
        set(value) = save { Skins.setDesign(value.design) }
    val serverOverride: Boolean get() = Skins.getDesign() == Design.PACK && Skins.isServerOverride()

    var throughWalls: Boolean
        get() = Settings.markThroughWalls
        set(value) = save { Settings.markThroughWalls = value }
    var sortAll: Boolean
        get() = Settings.sortAll
        set(value) {
            save { Settings.sortAll = value }
            Sorting.stockChanged()
        }
    val sortHint: String
        get() = labels.tr("stashbook.settings.sort.${if (sortAll) "all" else "best"}.hint", Sorting.key.translatedKeyMessage.string)
    val ranges: List<Range> = Sorting.RANGES.map { blocks ->
        Range(blocks, blocks?.let { labels.counted("stashbook.distance", it.toLong()) } ?: labels.tr("stashbook.settings.range.unlimited"))
    }
    var range: Range
        get() = ranges.first { it.blocks == Settings.sortRange }
        set(value) {
            save { Settings.sortRange = value.blocks }
            Sorting.stockChanged()
        }

    val leftPage: XmlPage = XmlPage.left(StashbookClient.id("settings"), this)
    private val pages = mapOf(
        Category.CAPTURE to XmlPage.right(StashbookClient.id("settings_capture"), this),
        Category.LOOK to XmlPage.right(StashbookClient.id("settings_look"), this),
        Category.MARKING to XmlPage.right(StashbookClient.id("settings_marking"), this),
        Category.WORLDS to worlds.page,
        Category.DATA to data.page,
    )
    val rightPage: XmlPage get() = pages.getValue(category)

    fun refresh() {
        worlds.refresh()
        data.refresh()
    }

    private fun save(change: () -> Unit) {
        change()
        Settings.save()
    }
}
