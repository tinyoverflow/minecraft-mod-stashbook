package io.github.tinyoverflow.stashbook.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lage des Behälterfensters, an dem das Lesezeichen hängt. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerFrameAccessor {
    @Accessor
    int getLeftPos();

    @Accessor
    int getTopPos();

    @Accessor
    int getImageWidth();
}
