package me.tinyoverflow.stashbook.film.mixin;

import me.tinyoverflow.stashbook.film.Film;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftFilmMixin {
    @Inject(method = "runTick", at = @At("HEAD"))
    private void film$before(CallbackInfo info) { Film.before(); }

    @Inject(method = "runTick", at = @At("TAIL"))
    private void film$after(CallbackInfo info) { Film.after(); }
}
