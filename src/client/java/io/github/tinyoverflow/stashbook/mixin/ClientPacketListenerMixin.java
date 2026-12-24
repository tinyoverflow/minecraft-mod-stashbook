package io.github.tinyoverflow.stashbook.mixin;

import io.github.tinyoverflow.stashbook.client.ContainerWatch;
import io.github.tinyoverflow.stashbook.client.PresenceCheck;
import io.github.tinyoverflow.stashbook.client.WorldProbe;
import io.github.tinyoverflow.stashbook.core.Arrival;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockChangedAckPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Liest mit, welche Welt der Server ankündigt wann der Inhalt eines Behälters eintrifft und wann ein Abbau bestätigt ist. Am TAIL läuft der Code bereits auf dem Render-Thread. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void stashbook$onLogin(ClientboundLoginPacket packet, CallbackInfo info) {
        WorldProbe.record(Arrival.LOGIN, packet.commonPlayerSpawnInfo(), packet.levels());
    }

    @Inject(method = "handleRespawn", at = @At("TAIL"))
    private void stashbook$onRespawn(ClientboundRespawnPacket packet, CallbackInfo info) {
        WorldProbe.record(Arrival.RESPAWN, packet.commonPlayerSpawnInfo(), null);
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void stashbook$onContent(ClientboundContainerSetContentPacket packet, CallbackInfo info) {
        ContainerWatch.contentArrived(packet.containerId());
    }

    @Inject(method = "handleBlockChangedAck", at = @At("TAIL"))
    private void stashbook$onBlockChangedAck(ClientboundBlockChangedAckPacket packet, CallbackInfo info) {
        PresenceCheck.breakConfirmed(packet.sequence());
    }
}
