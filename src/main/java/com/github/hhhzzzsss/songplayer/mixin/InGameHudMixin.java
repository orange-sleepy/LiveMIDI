package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.playing.ProgressDisplay;
import net.minecraft.client.gui.GuiGraphics;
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

    @Inject(at = @At("TAIL"), method = "renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;)V", require = 0)
    private void onRenderHeldItemTooltip(GuiGraphics context, CallbackInfo ci) {
        ProgressDisplay.getInstance().onRenderHUD(context, toolHighlightTimer);
    }

    // NeoForge draws the item name through an overload with a Y offset instead
    @Inject(at = @At("TAIL"), method = "renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;I)V", require = 0)
    private void onRenderHeldItemTooltipNeoForge(GuiGraphics context, int yShift, CallbackInfo ci) {
        ProgressDisplay.getInstance().onRenderHUD(context, toolHighlightTimer);
    }
}
