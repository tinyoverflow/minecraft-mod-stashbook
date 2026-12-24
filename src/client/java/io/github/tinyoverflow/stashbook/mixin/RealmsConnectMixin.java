package io.github.tinyoverflow.stashbook.mixin;

import com.mojang.realmsclient.dto.RealmsServer;
import io.github.tinyoverflow.stashbook.client.WorldProbe;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.realms.RealmsConnect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Realms wechseln ihre Adresse, nur die ID bleibt gleich. */
@Mixin(RealmsConnect.class)
abstract class RealmsConnectMixin {
    @Inject(method = "connect", at = @At("HEAD"))
    private void stashbook$onConnect(RealmsServer server, ServerAddress address, CallbackInfo info) {
        WorldProbe.setRealm(server.id);
    }
}
