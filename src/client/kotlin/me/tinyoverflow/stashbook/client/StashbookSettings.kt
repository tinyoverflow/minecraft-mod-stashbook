package me.tinyoverflow.stashbook.client

import me.tinyoverflow.bookbinder.api.BookInfo
import me.tinyoverflow.bookbinder.api.BookbinderMod
import me.tinyoverflow.bookbinder.api.UpdateSource
import me.tinyoverflow.bookbinder.api.settings.Setting
import me.tinyoverflow.bookbinder.api.settings.SettingValue
import me.tinyoverflow.bookbinder.api.settings.SettingsCategory
import me.tinyoverflow.bookbinder.api.settings.SettingsChapter
import me.tinyoverflow.stashbook.client.book.BookScreen
import me.tinyoverflow.stashbook.client.book.DataPage
import me.tinyoverflow.stashbook.client.book.WorldsPage
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent

/** Das Kapitel von Stashbook im gemeinsamen Buch mit den Einstellungen. Jede Änderung wird sofort gespeichert. */
object StashbookSettings : BookbinderMod {
    /** Ein `null` als Wert versteht das Einstellungsbuch als „nichts gewählt“. */
    private const val UNLIMITED = 0

    override fun getUpdates(): UpdateSource = UpdateSource.github("tinyoverflow/minecraft-mod-stashbook").withModrinth("DjS78lgX")

    override fun getBooks(): List<BookInfo> = listOf(
        BookScreen.Tab.entries.fold(BookInfo.of(BookScreen.ID, Component.translatable("stashbook.title"))) { book, tab ->
            book.withTab(tab.id, Component.translatable(tab.title))
        },
    )

    override fun createSettings() = SettingsChapter().apply {
        category("capture", "general").add(
            Setting.toggle(tr("auto"), value(false, { Settings.autoTrack }) { Settings.autoTrack = it }).setDescription(tr("auto.hint")),
            Setting.toggle(tr("bookmark"), value(true, { Settings.showBookmark }) { Settings.showBookmark = it }).setDescription(tr("bookmark.hint")),
            Setting.toggle(tr("labels"), value(true, { Settings.showLabels }) { Settings.showLabels = it }).setDescription(tr("labels.hint")),
        )
        category("marking", "general").add(
            Setting.toggle(tr("walls"), value(true, { Settings.markThroughWalls }) { Settings.markThroughWalls = it }).setDescription(tr("walls.hint")),
            sortView(),
            range(),
        )
        category("toasts", "general").add(
            Setting.toggle(tr("toasts.sorting"), value(true, { Settings.toastSorting }) { Settings.toastSorting = it }).setDescription(tr("toasts.sorting.hint")),
            Setting.toggle(tr("toasts.containers"), value(true, { Settings.toastContainers }) { Settings.toastContainers = it }).setDescription(tr("toasts.containers.hint")),
        )
        category("worlds", "stored").setUnavailable(::outsideOfWorlds)
            .setPage({ WorldsPage(stash()).page }, tr("worlds.name"), tr("worlds.delete"))
        category("data", "stored").setUnavailable(::outsideOfWorlds)
            .setPage({ DataPage(stash()).page }, tr("data.hint"))
    }

    private fun sortView(): Setting<SortView> {
        val value = value(SortView.BEST, { Settings.sortView }) {
            Settings.sortView = it
            Sorting.stockChanged()
        }
        return Setting.choice(tr("sort"), SortView.entries, { tr("sort.${it.name.lowercase()}") }, value)
            .setDescription { view: SortView -> tr("sort.${view.name.lowercase()}.hint", Sorting.key.translatedKeyMessage) }
    }

    private fun range(): Setting<Int> {
        val value = value(Sorting.DEFAULT_RANGE, { Settings.sortRange ?: UNLIMITED }) { blocks ->
            Settings.sortRange = blocks.takeIf { it != UNLIMITED }
            Sorting.stockChanged()
        }
        return Setting.choice(tr("range"), Sorting.RANGES.map { it ?: UNLIMITED }, ::distance, value).setDescription(tr("range.hint"))
    }

    private fun distance(blocks: Int): Component =
        if (blocks == UNLIMITED) tr("range.unlimited") else Component.translatable("stashbook.distance.other", blocks)

    private fun SettingsChapter.category(id: String, section: String): SettingsCategory =
        addCategory(id, tr(id)).setGroup(tr("section.$section")).setDescription(tr("$id.description"))

    private fun outsideOfWorlds(): Component? = tr("no_world").takeIf { Session.stash == null }

    private fun stash() = checkNotNull(Session.stash) { "Ohne Welt gibt es keinen Bestand" }

    private fun <T : Any> value(standard: T, get: () -> T, set: (T) -> Unit): SettingValue<T> = SettingValue.of(standard, get) {
        set(it)
        Settings.save()
    }

    private fun tr(key: String, vararg values: Any): MutableComponent = Component.translatable("stashbook.settings.$key", *values)
}
