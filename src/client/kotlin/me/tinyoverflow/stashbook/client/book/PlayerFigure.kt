package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.Pen
import me.tinyoverflow.bookbinder.api.widget.BookWidget
import me.tinyoverflow.bookbinder.api.xml.Element
import me.tinyoverflow.bookbinder.api.xml.Elements
import me.tinyoverflow.stashbook.client.StashbookClient
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component

/** Kleine Spielfigur, steht für „hier bist du“. In den XML-Dateien heißt sie `<my:player/>`. */
class PlayerFigure : BookWidget(Area(0, 0, 6, 11)) {
    override fun draw(pen: Pen, delta: Float) {
        pen.graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE, area.x, area.y, area.w, area.h)
        if (pen.hovers(area)) pen.tooltip = listOf(Component.translatable("stashbook.world.here"))
    }

    companion object {
        private val SPRITE = StashbookClient.id("player")

        fun register() = Elements.register(StashbookClient.id("player"), Element.widget("A small figure that says: you are here.") { PlayerFigure() })
    }
}
