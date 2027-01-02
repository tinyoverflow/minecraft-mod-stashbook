package me.tinyoverflow.stashbook.client

import me.tinyoverflow.stashbook.mixin.ContainerFrameAccessor
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents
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

/** Etikett unter dem Lesezeichen: grau = leer, gelb = beschriftet. Danach wählt ein Klick auf ein Item, was in die Kiste gehört. */
class LabelButton(private val open: OpenContainer, x: Int, y: Int) : AbstractButton(x, y, BookmarkButton.WIDTH, BookmarkButton.HEIGHT, NAME) {
    private val icon = ItemStack(Items.NAME_TAG)

    init {
        setTooltip(Tooltip.create(NAME))
    }

    override fun onPress(input: InputWithModifiers) = open.labelNote.toggle()

    override fun extractContents(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        active = open.contentSeen
        val sprite = (if (open.entry?.labels.isNullOrEmpty()) "off" else "on") + if (isHovered || open.labelNote.assigning) "_hovered" else ""
        g.blitSprite(RenderPipelines.GUI_TEXTURED, StashbookClient.id("label/$sprite"), x, y, width, height)
        g.fakeItem(icon, x + 1 + (width - 1 - 16) / 2, y + (height - 16) / 2)
    }

    override fun shouldTakeFocusAfterInteraction() = false

    override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)

    companion object {
        private val NAME = Component.translatable("stashbook.label.button")
        private const val TOP = 14
        private const val GAP = 2

        fun attach(open: OpenContainer, frame: ContainerFrameAccessor) {
            val screen = open.screen
            val top = frame.topPos + TOP + if (Settings.showBookmark) BookmarkButton.HEIGHT + GAP else 0
            val button = LabelButton(open, frame.leftPos - BookmarkButton.WIDTH, top)
            val book = open.labelNote
            Screens.getWidgets(screen).add(button)
            ScreenEvents.afterExtract(screen).register { _, g, mouseX, mouseY, _ -> book.draw(g, mouseX, mouseY) }
            // Beim Zuordnen wählt ein Klick ein Item aus, statt es zu bewegen.
            ScreenMouseEvents.allowMouseClick(screen).register { _, event -> !book.clicked(event) }
            ScreenMouseEvents.allowMouseRelease(screen).register { _, event -> !book.released() && !button.isMouseOver(event.x(), event.y()) }
            ScreenMouseEvents.allowMouseScroll(screen).register { _, x, y, _, amount -> !book.scrolled(x, y, amount) }
            ScreenKeyboardEvents.allowKeyPress(screen).register { _, event -> !(event.isEscape && book.back()) }
        }
    }
}
