package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.ButtonStyle
import io.github.tinyoverflow.bookbinder.api.Pen
import io.github.tinyoverflow.stashbook.core.Stash

/** Alles löschen, was das Buch zu diesem Server weiß. */
class DataPage(private val labels: Labels, private val stash: Stash, private val wiped: () -> Unit) {
    private var confirming = false
    private var containers = 0
    private var hasData = false

    fun refresh() {
        val state = stash.state
        confirming = false
        containers = state.containers.size
        hasData = containers > 0 || state.excluded.isNotEmpty() || state.excludedEnder.isNotEmpty() || state.worlds.any { it.name != null }
    }

    fun draw(pen: Pen) {
        val colors = pen.skin.page
        val server = labels.server(stash.state.server)
        pen.paragraph(server, 208, 33, colors.text, 2)
        pen.text(labels.counted("stashbook.containers", containers.toLong()), 208, 55, colors.muted, colors.shadow)
        pen.paragraph(labels.tr("stashbook.settings.data.hint"), 208, 74, colors.muted, 6)
        if (confirming) {
            val key = "stashbook.settings.data.confirm." + if (containers == 1) "one" else "other"
            pen.paragraph(labels.tr(key, server, containers), 208, 148, colors.heading, 4)
        }
        val label = if (confirming) "stashbook.settings.delete.confirm" else "stashbook.settings.data.delete"
        pen.button(DELETE_BUTTON, labels.tr(label), ButtonStyle.NORMAL, hasData)
    }

    fun click(x: Double, y: Double): Boolean {
        val hit = DELETE_BUTTON.contains(x, y) && hasData
        if (hit && confirming) {
            stash.clear()
            wiped()
            refresh()
        } else {
            confirming = hit
        }
        return hit
    }

    companion object {
        val DELETE_BUTTON = Area(206, 190, 176, 17)
    }
}
