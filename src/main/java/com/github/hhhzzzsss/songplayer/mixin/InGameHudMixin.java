package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.playing.ProgressDisplay;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public class InGameHudMixin {
    @Shadow
    private int toolHighlightTimer;

    @Inject(at = @At("TAIL"), method = "renderSelectedItemName(Lcom/mojang/blaze3d/vertex/PoseStack;)V")
    private void onRenderHeldItemTooltip(PoseStack context, CallbackInfo ci) {
        ProgressDisplay.getInstance().onRenderHUD(context, toolHighlightTimer);
    }

}
