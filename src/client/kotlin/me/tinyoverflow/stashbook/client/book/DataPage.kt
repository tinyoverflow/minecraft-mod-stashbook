package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.Session
import me.tinyoverflow.stashbook.client.StashbookClient
import me.tinyoverflow.stashbook.core.Stash
import net.minecraft.client.Minecraft

/** Hinter `settings_data.xml`: alles löschen, was das Buch zu diesem Server weiß. */
class DataPage(private val stash: Stash) {
    private val labels = Labels(Minecraft.getInstance(), emptyList(), stash::worldName)
    private var containers = 0
    var hasData: Boolean = false
        private set
    val server: String get() = labels.server(stash.state.server)
    val count: String get() = labels.counted("stashbook.containers", containers.toLong())
    val warning: String get() = labels.tr("stashbook.settings.data.confirm." + if (containers == 1) "one" else "other", server, containers)

    val page: XmlPage = XmlPage.right(StashbookClient.id("settings_data"), this)

    init {
        refresh()
    }

    private fun refresh() {
        val state = stash.state
        containers = state.containers.size
        hasData = containers > 0 || state.excluded.isNotEmpty() || state.excludedEnder.isNotEmpty() || state.worlds.any { it.name != null }
    }

    fun delete() {
        stash.clear()
        Session.wiped(stash)
        refresh()
    }
}
