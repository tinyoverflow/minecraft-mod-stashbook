package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.MAX_WORLD_NAME
import me.tinyoverflow.stashbook.core.Stash
import me.tinyoverflow.stashbook.core.WorldKey

/** Hinter `settings_worlds.xml`: Welten des aktuellen Servers benennen und löschen. */
class WorldsPage(
    private val labels: Labels,
    private val stash: Stash,
    private val current: WorldKey,
    private val renamed: () -> Unit,
    private val deleted: () -> Unit,
) {
    class Row(val world: WorldKey, private val count: Int, val here: Boolean, private val labels: Labels) {
        val name: String get() = labels.world(world)

        /** Ist die Welt benannt, hilft der Vorschlagsname beim Wiedererkennen. */
        val details: String
            get() = listOfNotNull(
                labels.counted("stashbook.containers", count.toLong()),
                labels.suggested(world).takeIf { it != name },
            ).joinToString(" · ")
    }

    var rows: List<Row> = emptyList()
        private set
    val worlds: List<WorldKey> get() = rows.map { it.world }
    var selected: Row? = null
        set(value) {
            field = value
            typed = value?.let { stash.worldName(it.world) }.orEmpty()
        }

    /** Der Text im Feld, so wie er getippt wurde. Gespeichert wird er ohne überflüssige Leerzeichen. */
    private var typed = ""
    var name: String
        get() = typed
        set(value) {
            typed = value
            val world = selected?.world ?: return
            val before = stash.worldName(world)
            stash.rename(world, value)
            if (stash.worldName(world) != before) renamed()
        }
    val maxLength: Int get() = MAX_WORLD_NAME
    val suggested: String get() = selected?.let { labels.suggested(it.world) }.orEmpty()

    val deletable: Boolean get() = selected?.let { stash.countIn(it.world) > 0 || stash.worldName(it.world) != null } == true
    val warning: String
        get() {
            val world = selected?.world ?: return ""
            val count = stash.countIn(world)
            return labels.tr("stashbook.settings.worlds.confirm." + if (count == 1) "one" else "other", labels.world(world), count)
        }

    val page: XmlPage = XmlPage.right(StashbookClient.id("settings_worlds"), this)

    /** Welten ohne Behälter und Namen stehen nur da, wenn der Spieler gerade dort ist. */
    fun refresh() {
        val before = selected?.world
        rows = stash.state.worlds.map { Row(it.key, stash.countIn(it.key), it.key == current, labels) }
            .filter { it.here || stash.countIn(it.world) > 0 || stash.worldName(it.world) != null }
            .sortedWith(compareByDescending<Row> { it.here }.thenByDescending { stash.countIn(it.world) })
        selected = rows.firstOrNull { it.world == before } ?: rows.firstOrNull()
    }

    fun delete() {
        stash.deleteWorld(selected?.world ?: return)
        refresh()
        deleted()
    }
}
