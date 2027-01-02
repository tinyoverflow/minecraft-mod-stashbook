package me.tinyoverflow.stashbook.mixin;

import me.tinyoverflow.stashbook.client.ContainerWatch;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Unter dem Menü und dem Zettel reagieren die Plätze der Kiste nicht auf die Maus. */
@Mixin(AbstractContainerScreen.class)
abstract class ContainerHoverMixin {
    @Inject(method = "getHoveredSlot", at = @At("HEAD"), cancellable = true)
    private void stashbook$covered(double x, double y, CallbackInfoReturnable<@Nullable Slot> info) {
        if (ContainerWatch.covers((AbstractContainerScreen<?>) (Object) this, x, y)) info.setReturnValue(null);
    }
}
