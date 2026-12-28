package me.tinyoverflow.stashbook.film.mixin;

import me.tinyoverflow.stashbook.film.Film;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
abstract class SoundEngineFilmMixin {
    @Inject(method = "play", at = @At("HEAD"))
    private void film$hear(SoundInstance sound, CallbackInfoReturnable<?> info) { Film.hear(sound); }
}
