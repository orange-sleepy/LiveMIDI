package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Since 26.x, every time a block is hit the client also plays the block's hit sound and spawns break particles.
 * SongPlayer hits a noteblock for every note, so this doubled the number of sounds (each one eats a slot of the
 * sound engine's 247 channels) and made notes get skipped. These effects are useless here, so they are skipped
 * while SongPlayer is active. This is purely client-side, so it also works in multiplayer.
 */
@Mixin(ClientLevel.class)
public class ClientLevelBreakEffectsMixin {
    @Inject(at = @At("HEAD"), method = "addBreakingBlockEffects(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)V", cancellable = true)
    private void songplayer$skipHitEffects(BlockPos pos, Direction direction, boolean playSound, CallbackInfo ci) {
        if (!SongHandler.getInstance().isIdle()) {
            ci.cancel();
        }
    }

    @Inject(at = @At("HEAD"), method = "addDestroyBlockEffect(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V", cancellable = true)
    private void songplayer$skipDestroyEffects(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (!SongHandler.getInstance().isIdle()) {
            ci.cancel();
        }
    }
}
