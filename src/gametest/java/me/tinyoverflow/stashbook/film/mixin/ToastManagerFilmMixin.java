package me.tinyoverflow.stashbook.film.mixin;

import me.tinyoverflow.stashbook.film.Film;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Toasts are above the game and all screens, and so is this. */
@Mixin(value = ToastManager.class, priority = 2000)
abstract class ToastManagerFilmMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void film$draw(GuiGraphicsExtractor g, CallbackInfo info) { Film.draw(g); }
}
