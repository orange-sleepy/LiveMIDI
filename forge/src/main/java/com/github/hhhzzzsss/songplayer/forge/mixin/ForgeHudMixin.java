package com.github.hhhzzzsss.songplayer.forge.mixin;

import com.github.hhhzzzsss.songplayer.playing.ProgressDisplay;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge draws the held item name through its own overload, so the progress display hooks that one. */
@Mixin(Gui.class)
public class ForgeHudMixin {
    @Shadow
    protected int toolHighlightTimer;

    // Forge draws the item name through an overload with a Y offset instead
    // Added by Forge, so it has no obfuscated name to map to
    @Inject(at = @At("TAIL"), method = "renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;I)V", remap = false)
    private void onRenderHeldItemTooltipNeoForge(GuiGraphics context, int yShift, CallbackInfo ci) {
        ProgressDisplay.getInstance().onRenderHUD(context, toolHighlightTimer);
    }
}
