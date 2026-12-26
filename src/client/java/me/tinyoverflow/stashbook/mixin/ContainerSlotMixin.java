package me.tinyoverflow.stashbook.mixin;

import me.tinyoverflow.stashbook.client.SortingSlots;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hervorhebung hinter den Items, die in den offenen Behälter gehören. */
@Mixin(AbstractContainerScreen.class)
abstract class ContainerSlotMixin {
    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void stashbook$highlight(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo info) {
        SortingSlots.draw(g, slot);
    }
}
