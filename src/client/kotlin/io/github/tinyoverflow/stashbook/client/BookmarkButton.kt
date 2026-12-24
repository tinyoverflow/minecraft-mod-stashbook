package io.github.tinyoverflow.stashbook.client

import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.input.InputWithModifiers
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Lesezeichen am rechten Rand eines Behälters: grau = nicht erfasst, rot = erfasst. */
class BookmarkButton(private val open: OpenContainer, x: Int, y: Int) : AbstractButton(x, y, WIDTH, HEIGHT, Component.empty()) {
    private val icon = ItemStack(Items.BOOK)
    private var shown: Boolean? = null

    val tracked: Boolean get() = open.tracked

    override fun onPress(input: InputWithModifiers) = ContainerWatch.toggle(open)

    override fun extractContents(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        // Vor dem Inhalt gäbe es nichts zu merken.
        active = open.contentSeen
        val tracked = tracked
        if (tracked != shown) {
            shown = tracked
            message = Component.translatable(if (tracked) "stashbook.bookmark.remove" else "stashbook.bookmark.add")
            setTooltip(Tooltip.create(message))
        }
        val sprite = (if (tracked) "on" else "off") + if (isHovered) "_hovered" else ""
        g.blitSprite(RenderPipelines.GUI_TEXTURED, StashbookClient.id("bookmark/$sprite"), x, y, width, height)
        g.fakeItem(icon, x + (width - 1 - 16) / 2, y + (height - 16) / 2)
    }

    /** Sonst löste die Leertaste nach einem Klick das Lesezeichen erneut aus. */
    override fun shouldTakeFocusAfterInteraction() = false

    override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)

    companion object {
        const val WIDTH = 25
        const val HEIGHT = 28
        private const val TOP = 14

        fun attach(open: OpenContainer, left: Int, top: Int, imageWidth: Int) {
            val button = BookmarkButton(open, left + imageWidth, top + TOP)
            Screens.getWidgets(open.screen).add(button)
            // Minecraft wirft beim Loslassen außerhalb des Fensters das Item am Mauszeiger weg.
            ScreenMouseEvents.allowMouseRelease(open.screen).register { _, event -> !button.isMouseOver(event.x(), event.y()) }
        }
    }
}
