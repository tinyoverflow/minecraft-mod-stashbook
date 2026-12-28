package me.tinyoverflow.stashbook

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.BookbinderScreen
import me.tinyoverflow.bookbinder.api.widget.BookOverlay
import me.tinyoverflow.bookbinder.api.widget.BookWidget
import me.tinyoverflow.bookbinder.api.widget.ConfirmButton
import me.tinyoverflow.bookbinder.api.widget.EntryView
import me.tinyoverflow.bookbinder.api.widget.SettingRow
import me.tinyoverflow.bookbinder.api.xml.XmlPage
import me.tinyoverflow.stashbook.client.book.BookScreen
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext

/** Findet, was auf den Seiten des Buchs steht, über den Namen aus den XML-Dateien. */
private fun BookScreen.widget(page: XmlPage?, name: String): BookWidget =
    checkNotNull(page) { "Die Seite ist leer" }.find(name, BookWidget::class.java).orElseThrow { AssertionError("Kein Element „$name“") }

private fun <T> ClientGameTestContext.read(action: (BookScreen) -> T): T =
    computeOnClient<T, RuntimeException> { action(it.gui.screen() as BookScreen) }

internal fun ClientGameTestContext.click(area: Area) = click(area.centerX, area.centerY)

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

/** Wo der erste Treffer der Suche steht. */
internal fun ClientGameTestContext.firstResult(): Area = read { book ->
    @Suppress("UNCHECKED_CAST")
    val view = book.widget(book.leftPage, "list") as EntryView<Any>
    checkNotNull(view.getEntryArea(view.entries.first())) { "Kein Treffer zu sehen" }
}

internal fun ClientGameTestContext.clickLeftEntry(name: String, entry: (BookScreen) -> Any) = click(entryArea({ it.leftPage }, name, entry))
internal fun ClientGameTestContext.clickRightEntry(name: String, entry: (BookScreen) -> Any) = click(entryArea({ it.rightPage }, name, entry))

internal fun ClientGameTestContext.openTab(tab: BookScreen.Tab) =
    click(read { checkNotNull(it.getTabArea(tab.id)) { "Kein Reiter für $tab" } })

/** Kategorien im Kapitel von Stashbook, in ihrer Reihenfolge. */
internal enum class Category { CAPTURE, MARKING, TOASTS, WORLDS, DATA }

/** Öffnet die Einstellungen aus dem Buch heraus, das gerade offen ist. */
internal fun ClientGameTestContext.openSettings(category: Category) {
    click(read { checkNotNull(it.settingsTabArea) { "Kein Reiter für die Einstellungen" } })
    openCategory(category)
}

internal fun ClientGameTestContext.categoryArea(category: Category): Area = onSettings { book ->
    @Suppress("UNCHECKED_CAST")
    val list = book.tab.left().widgets().filterIsInstance<EntryView<*>>().single() as EntryView<Any>
    checkNotNull(list.getEntryArea(list.entries[category.ordinal])) { "$category ist nicht zu sehen" }
}

internal fun ClientGameTestContext.openCategory(category: Category) {
    click(categoryArea(category))
    input.setCursorPos(1.0, 1.0)
    waitTicks(12)
}

internal fun <T> ClientGameTestContext.onSettings(action: (BookbinderScreen) -> T): T =
    computeOnClient<T, RuntimeException> { action(it.gui.screen() as BookbinderScreen) }

private fun tree(widgets: List<BookWidget>): List<BookWidget> = widgets.flatMap { listOf(it) + tree(it.children) }

/** Das Element Nummer [index] dieser Art auf der rechten Seite der Einstellungen. */
internal inline fun <reified T : BookWidget> ClientGameTestContext.setting(index: Int = 0): T = settings(T::class.java)[index]

internal fun <T : BookWidget> ClientGameTestContext.settings(type: Class<T>): List<T> =
    onSettings { tree(it.tab.right().widgets()).filterIsInstance(type).filter { it.isVisible } }

internal fun ClientGameTestContext.areaOf(widget: BookWidget): Area = onSettings { widget.area }

/** Der einzige Knopf mit Rückfrage auf der rechten Seite. */
private fun ClientGameTestContext.confirmButton(): ConfirmButton = settings(ConfirmButton::class.java).single()

/** Drückt den Knopf mit Rückfrage und wartet, bis der Zettel offen ist. */
internal fun ClientGameTestContext.ask() {
    openNote(confirmButton())
}

/** Bestätigt auch die Rückfrage. */
internal fun ClientGameTestContext.confirm() {
    val note = openNote(confirmButton())
    // Der letzte Knopf bestätigt.
    click(onSettings { tree(note.children).last { it.children.isEmpty() }.area })
    waitFor { !note.isShowing }
}

/** Wählt in Zeile [row] den Wert Nummer [index] auf dem ausgeklappten Zettel. */
internal fun ClientGameTestContext.choose(row: Int, index: Int, count: Int) {
    val note = openNote(setting<SettingRow>(row))
    val area = onSettings { note.area }
    click(area.centerX, area.y + area.h * (index + 0.5) / count)
    waitFor { !note.isShowing }
}

/** Schließt den offenen Zettel, ohne etwas zu wählen. */
internal fun ClientGameTestContext.dismiss() {
    val note = checkNotNull(confirmButton().overlay)
    click(5.0, 5.0)
    waitFor { !note.isShowing }
}

private fun ClientGameTestContext.openNote(widget: BookWidget): BookOverlay {
    click(areaOf(widget))
    val note = onSettings { checkNotNull(widget.overlay) { "$widget öffnet nichts" } }
    waitFor { note.acceptsClick(true) }
    return note
}
