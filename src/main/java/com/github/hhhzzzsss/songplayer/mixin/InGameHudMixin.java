package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.playing.ProgressDisplay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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

    @Inject(at = @At("TAIL"), method = "extractSelectedItemName(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", require = 0)
    private void onRenderHeldItemTooltip(GuiGraphicsExtractor context, CallbackInfo ci) {
        ProgressDisplay.getInstance().onRenderHUD(context, toolHighlightTimer);
    }

    // NeoForge draws the item name through an overload with a Y offset instead
    @Inject(at = @At("TAIL"), method = "extractSelectedItemName(Lnet/minecraft/client/gui/GuiGraphicsExtractor;I)V", require = 0)
    private void onRenderHeldItemTooltipNeoForge(GuiGraphicsExtractor context, int yShift, CallbackInfo ci) {
        ProgressDisplay.getInstance().onRenderHUD(context, toolHighlightTimer);
    }
}
