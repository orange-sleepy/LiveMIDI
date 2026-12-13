package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import net.minecraft.client.renderer.LevelEventHandler;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelEventHandler.class)
public class LevelEventHandlerMixin {
    private static int suppressedBlockBreakEvents = 0;

    // Level event 2001 is the sound and particles of a block being broken, sent by the server
    @Inject(at = @At("HEAD"), method = "levelEvent(ILnet/minecraft/core/BlockPos;I)V", cancellable = true)
    public void onLevelEvent(int type, BlockPos pos, int data, CallbackInfo ci) {
        if (type == 2001 && !SongHandler.getInstance().isIdle()) {
            ci.cancel();
            suppressedBlockBreakEvents++;
            if (suppressedBlockBreakEvents == 1 || suppressedBlockBreakEvents % 100 == 0) {
                System.out.println("[SongPlayer] Suppressed " + suppressedBlockBreakEvents + " block break level events");
            }
        }
    }
}
