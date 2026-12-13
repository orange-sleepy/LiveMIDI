package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.LocalPlayer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
public class ClientPlayerEntityMixin {
    // Vanilla and Fabric read Abilities.mayfly, NeoForge calls its own mayFly() method instead: one of the two applies
    @ModifyExpressionValue(method = "aiStep()V", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Abilities;mayfly:Z", opcode = Opcodes.GETFIELD), require = 0)
    private boolean getAllowFlying(boolean allowFlying) {
        return allowFlyingWhilePlaying(allowFlying);
    }

    @ModifyExpressionValue(method = "aiStep()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;mayFly()Z"), require = 0)
    private boolean getAllowFlyingNeoForge(boolean allowFlying) {
        return allowFlyingWhilePlaying(allowFlying);
    }

    private static boolean allowFlyingWhilePlaying(boolean allowFlying) {
        if (!SongHandler.getInstance().isIdle()) {
            return true;
        } else {
            return allowFlying;
        }
    }
}
