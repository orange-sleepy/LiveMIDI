package com.github.hhhzzzsss.songplayer.neoforge.mixin;

import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** NeoForge checks flying with its own mayFly() method instead of reading Abilities.mayfly. */
@Mixin(LocalPlayer.class)
public class NeoForgePlayerMixin {
    @ModifyExpressionValue(method = "aiStep()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;mayFly()Z"))
    private boolean getAllowFlyingNeoForge(boolean allowFlying) {
        return !SongHandler.getInstance().isIdle() || allowFlying;
    }
}
