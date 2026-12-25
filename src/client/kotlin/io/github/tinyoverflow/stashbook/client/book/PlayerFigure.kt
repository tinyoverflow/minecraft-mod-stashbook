package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.bookbinder.api.Area
import io.github.tinyoverflow.bookbinder.api.Pen
import io.github.tinyoverflow.stashbook.client.StashbookClient
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component

internal const val PLAYER_WIDTH = 6
private const val PLAYER_HEIGHT = 11
private val PLAYER = StashbookClient.id("player")

/** Kleine Spielfigur mit den Füßen auf [bottom], steht für „hier bist du“. */
internal fun Pen.player(right: Int, bottom: Int, tooltip: String) {
    val area = Area(right - PLAYER_WIDTH, bottom - PLAYER_HEIGHT, PLAYER_WIDTH, PLAYER_HEIGHT)
    graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PLAYER, area.x, area.y, area.w, area.h)
    if (hovers(area)) this.tooltip = listOf(Component.literal(tooltip))
}
