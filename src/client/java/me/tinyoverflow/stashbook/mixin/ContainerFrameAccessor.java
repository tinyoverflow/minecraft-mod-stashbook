package me.tinyoverflow.stashbook.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lage des Behälterfensters, an dem Lesezeichen und Etikett hängen, und der Platz unter der Maus. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerFrameAccessor {
    @Accessor
    int getLeftPos();

    @Accessor
    int getTopPos();

    @Accessor
    int getImageWidth();

    @Accessor
    int getImageHeight();

    @Accessor
    @Nullable Slot getHoveredSlot();
}
