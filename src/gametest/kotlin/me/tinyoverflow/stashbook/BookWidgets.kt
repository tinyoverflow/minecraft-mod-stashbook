package me.tinyoverflow.stashbook

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.widget.BookOverlay
import me.tinyoverflow.bookbinder.api.widget.BookWidget
import me.tinyoverflow.bookbinder.api.widget.EntryView
import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.book.BookScreen
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext

/** Findet, was auf den Seiten des Buchs steht, über den Namen aus den XML-Dateien. */
private fun BookScreen.widget(page: XmlPage?, name: String): BookWidget =
    checkNotNull(page) { "Die Seite ist leer" }.find(name, BookWidget::class.java).orElseThrow { AssertionError("Kein Element „$name“") }

private fun <T> ClientGameTestContext.read(action: (BookScreen) -> T): T =
    computeOnClient<T, RuntimeException> { action(it.gui.screen() as BookScreen) }

private fun ClientGameTestContext.click(area: Area) = click(area.centerX, area.centerY)

/** Zeigt auf ein Element der rechten Seite. */
internal fun ClientGameTestContext.pointRight(name: String) {
    val area = read { it.widget(it.rightPage, name).area }
    point(area.centerX, area.centerY)
}

/** Zeigt auf eine Stelle in einem Element der rechten Seite, gemessen von dessen Ecke. */
internal fun ClientGameTestContext.pointRight(name: String, x: Double, y: Double) {
    val area = read { it.widget(it.rightPage, name).area }
    point(area.x + x, area.y + y)
}

/** Klickt ein Element der rechten Seite an. */
internal fun ClientGameTestContext.clickRight(name: String) = click(read { it.widget(it.rightPage, name).area })

/** Wo ein Eintrag einer Liste steht. */
internal fun ClientGameTestContext.entryArea(page: (BookScreen) -> XmlPage?, name: String, entry: (BookScreen) -> Any): Area = read { book ->
    @Suppress("UNCHECKED_CAST")
    val view = book.widget(page(book), name) as EntryView<Any>
    checkNotNull(view.getEntryArea(entry(book))) { "Kein solcher Eintrag in „$name“" }
}

internal fun ClientGameTestContext.clickLeftEntry(name: String, entry: (BookScreen) -> Any) = click(entryArea({ it.leftPage }, name, entry))
internal fun ClientGameTestContext.clickRightEntry(name: String, entry: (BookScreen) -> Any) = click(entryArea({ it.rightPage }, name, entry))

/** Drückt einen Knopf mit Rückfrage und wartet, bis der Zettel offen ist. */
internal fun ClientGameTestContext.ask(name: String) {
    openNote(name)
}

/** Bestätigt auch die Rückfrage. */
internal fun ClientGameTestContext.confirm(name: String) {
    val note = openNote(name)
    fun buttons(widget: BookWidget): List<BookWidget> = widget.children.flatMap { listOf(it) + buttons(it) }
    // Der letzte Knopf bestätigt.
    click(read { buttons(note).last { it.children.isEmpty() }.area })
    waitFor { !note.isShowing }
}

/** Wählt den Wert Nummer [index] auf dem ausgeklappten Zettel. */
internal fun ClientGameTestContext.choose(name: String, index: Int, count: Int) {
    val note = openNote(name)
    val area = read { note.area }
    click(area.centerX, area.y + area.h * (index + 0.5) / count)
    waitFor { !note.isShowing }
}

/** Schließt den offenen Zettel, ohne etwas zu wählen. */
internal fun ClientGameTestContext.dismiss(name: String) {
    val note = read { checkNotNull(it.widget(it.rightPage, name).overlay) }
    click(5.0, 5.0)
    waitFor { !note.isShowing }
}

private fun ClientGameTestContext.openNote(name: String): BookOverlay {
    clickRight(name)
    val note = read { checkNotNull(it.widget(it.rightPage, name).overlay) { "„$name“ öffnet nichts" } }
    waitFor { note.acceptsClick(true) }
    return note
}
