package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.ButtonStyle
import io.github.tinyoverflow.bookbinder.api.Pen
import io.github.tinyoverflow.bookbinder.api.ScrollArea
import io.github.tinyoverflow.bookbinder.api.TextLayout
import io.github.tinyoverflow.stashbook.core.MAX_WORLD_NAME
import io.github.tinyoverflow.stashbook.core.Stash
import io.github.tinyoverflow.stashbook.core.WorldKey
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.components.EditBox
import net.minecraft.network.chat.Component

/** Welten des aktuellen Servers benennen und löschen. */
class WorldsPage(
    private val labels: Labels,
    private val stash: Stash,
    private val current: WorldKey,
    private val renamed: () -> Unit,
    private val deleted: () -> Unit,
) {
    private class Row(val world: WorldKey, val count: Int)

    private var rows: List<Row> = emptyList()
    private var confirming = false
    val scroll = ScrollArea(Area(206, 28, 176, 92), 377)
    val worlds get() = rows.map { it.world }
    var selected = current
        private set

    /** Eingabefeld für den Namen, gehört dem Buch, solange diese Seite offen ist. */
    lateinit var field: EditBox
        private set

    fun createField(font: Font): EditBox {
        field = EditBox(font, 210, 141, 168, 10, Component.translatable("stashbook.settings.worlds.name"))
        field.isBordered = false
        field.setTextShadow(false)
        field.setMaxLength(MAX_WORLD_NAME)
        field.value = stash.worldName(selected).orEmpty()
        field.setResponder(::rename)
        return field
    }

    /** Welten ohne Behälter und Namen stehen nur da, wenn der Spieler gerade dort ist. */
    fun refresh() {
        rows = stash.state.worlds.map { Row(it.key, stash.countIn(it.key)) }
            .filter { it.world == current || it.count > 0 || stash.worldName(it.world) != null }
            .sortedWith(compareByDescending<Row> { it.world == current }.thenByDescending { it.count })
        scroll.content = rows.size * ROW
        select(rows.firstOrNull { it.world == selected }?.world ?: current)
    }

    private fun select(world: WorldKey) {
        selected = world
        confirming = false
        field.value = stash.worldName(world).orEmpty()
    }

    private fun rename(text: String) {
        val before = stash.worldName(selected)
        if (text == before.orEmpty()) return
        stash.rename(selected, text)
        if (stash.worldName(selected) != before) renamed()
    }

    fun draw(pen: Pen, delta: Float) {
        val colors = pen.skin.page
        pen.clip(scroll.view) { rows.forEachIndexed { i, row -> drawRow(pen, row, scroll.view.y + i * ROW - scroll.offset) } }
        scroll.draw(pen)

        pen.text(labels.tr("stashbook.settings.worlds.name"), 208, 126, colors.muted, colors.shadow)
        pen.skin.searchField(pen.graphics, 206, 138, 176, 14)
        field.setTextColor(pen.skin.field.color)
        field.setTextShadow(pen.skin.field.shadow)
        if (field.value.isEmpty()) pen.text(labels.suggested(selected), field.x + 4, field.y, pen.skin.fieldHint)
        field.extractRenderState(pen.graphics, pen.mouseX.toInt(), pen.mouseY.toInt(), delta)

        val count = stash.countIn(selected)
        if (confirming) {
            val key = "stashbook.settings.worlds.confirm." + if (count == 1) "one" else "other"
            pen.paragraph(labels.tr(key, labels.world(selected), count), 208, 158, colors.heading, 3)
        } else {
            pen.paragraph(labels.tr("stashbook.settings.worlds.hint"), 208, 158, colors.muted, 3)
        }
        val label = if (confirming) "stashbook.settings.delete.confirm" else "stashbook.settings.worlds.delete"
        pen.button(DELETE_BUTTON, labels.tr(label), ButtonStyle.NORMAL, deletable)
    }

    private fun drawRow(pen: Pen, row: Row, y: Int) {
        val view = scroll.view
        if (y + ROW <= view.y || y >= view.y + view.h) return
        val colors = pen.skin.page
        val w = view.w - if (scroll.canScroll()) 9 else 0
        if (row.world == selected) pen.skin.selection(pen.graphics, view.x, y, w, ROW, false)
        val name = labels.world(row.world)
        val count = labels.counted("stashbook.containers", row.count.toLong())
        // Ist die Welt benannt, hilft der Vorschlagsname beim Wiedererkennen.
        val origin = labels.suggested(row.world).takeIf { it != name }
        val textWidth = w - 14 - PLAYER_WIDTH
        if (row.world == current) pen.player(view.x + w - 5, y + 17, labels.tr("stashbook.world.here"))
        pen.text(TextLayout.fit(name, textWidth, pen::measure), view.x + 5, y + 3, colors.text, colors.shadow)
        pen.text(TextLayout.fit(listOfNotNull(count, origin).joinToString(" · "), textWidth, pen::measure), view.x + 5, y + 12, colors.muted, colors.shadow)
    }

    private val deletable get() = stash.countIn(selected) > 0 || stash.worldName(selected) != null

    fun click(x: Double, y: Double): Boolean {
        if (DELETE_BUTTON.contains(x, y)) {
            if (!deletable) return false
            if (!confirming) {
                confirming = true
                return true
            }
            stash.deleteWorld(selected)
            refresh()
            deleted()
            return true
        }
        confirming = false
        if (!scroll.view.contains(x, y)) return false
        select(rows.getOrNull(((y - scroll.view.y + scroll.offset) / ROW).toInt())?.world ?: return false)
        return true
    }

    companion object {
        private const val ROW = 22
        val DELETE_BUTTON = Area(206, 190, 176, 17)
        val NAME_FIELD = Area(206, 138, 176, 14)
    }
}
