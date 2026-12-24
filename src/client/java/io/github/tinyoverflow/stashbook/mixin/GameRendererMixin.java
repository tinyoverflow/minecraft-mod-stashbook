package io.github.tinyoverflow.stashbook.mixin;

import io.github.tinyoverflow.stashbook.client.MarkerOverlay;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nach der Welt samt Shadern, vor Hand und Oberfläche. Die Projektion der Welt gilt hier noch. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(
        method = "renderLevel",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V")
    )
    private void stashbook$drawMarker(CallbackInfo info) {
        MarkerOverlay.draw((GameRenderer) (Object) this);
    }
}
