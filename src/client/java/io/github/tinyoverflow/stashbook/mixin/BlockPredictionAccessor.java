package io.github.tinyoverflow.stashbook.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Zählt die Blockänderungen, die der Server noch bestätigen muss. */
@Mixin(ClientLevel.class)
public interface BlockPredictionAccessor {
    @Accessor
    BlockStatePredictionHandler getBlockStatePredictionHandler();
}
