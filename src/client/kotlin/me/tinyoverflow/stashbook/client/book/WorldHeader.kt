package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.TextLayout
import me.tinyoverflow.bookbinder.api.widget.BookWidget
import me.tinyoverflow.bookbinder.api.xml.Attribute
import me.tinyoverflow.bookbinder.api.xml.Element
import me.tinyoverflow.bookbinder.api.xml.Elements
import me.tinyoverflow.stashbook.client.StashbookClient

/** Überschrift über den Behältern einer Welt, mit der Spielfigur bei der aktuellen. In den XML-Dateien heißt sie `<my:world_header/>`. */
class WorldHeader(private val first: ContainerRow) : BookWidget(Area(0, 0, 0, 13)) {
    private val figure = PlayerFigure()

    override fun getMinWidth(): Int = 40

    override fun draw(pen: Pen, delta: Float) {
        val colors = pen.colors
        val room = if (first.here) area.w - 10 else area.w
        pen.text(TextLayout.fit(first.world, room, pen::measure), area.x, area.y + 2, colors.heading, colors.shadow)
        pen.line(area.x, area.y + 11, area.w, colors.line)
        if (!first.here) return
        figure.area = Area(area.x + area.w - 6, area.y, 6, 11)
        figure.draw(pen, delta)
    }

    companion object {
        fun register() = Elements.register(
            StashbookClient.id("world_header"),
            Element.widget("The name of a world above its containers.") { WorldHeader(it.value("Container").get() as ContainerRow) }
                .with(Attribute.value("Container", "The first ContainerRow of the world.").required()),
        )
    }
}
