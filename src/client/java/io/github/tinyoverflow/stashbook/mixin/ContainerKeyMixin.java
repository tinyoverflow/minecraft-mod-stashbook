package io.github.tinyoverflow.stashbook.mixin;

import io.github.tinyoverflow.stashbook.client.Sorting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Die Einsortier-Taste über einem Item. Ansichten mit Textfeld werten ihre Eingaben aus, bevor sie hier ankommen. */
@Mixin(AbstractContainerScreen.class)
abstract class ContainerKeyMixin {
    @Shadow
    protected @Nullable Slot hoveredSlot;

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void stashbook$sort(KeyEvent event, CallbackInfoReturnable<Boolean> info) {
        if (Sorting.keyPressed(event, hoveredSlot)) info.setReturnValue(true);
    }
}
