package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.CommandProcessor;
import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.LocalPlayer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.network.chat.Component;

@Mixin(LocalPlayer.class)
public class ClientPlayerEntityMixin {
    // In 1.19.2 chat messages are sent by LocalPlayer.chatSigned
    @Inject(at = @At("HEAD"), method = "chatSigned(Ljava/lang/String;Lnet/minecraft/network/chat/Component;)V", cancellable = true)
    private void onSendChatMessage(String content, Component preview, CallbackInfo ci) {
        if (CommandProcessor.processChatMessage(content)) {
            ci.cancel();
        }
    }

    // Vanilla, Fabric and Forge 1.19.2 read Abilities.mayfly here
    @ModifyExpressionValue(method = "aiStep()V", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Abilities;mayfly:Z", opcode = Opcodes.GETFIELD), require = 0)
    private boolean getAllowFlying(boolean allowFlying) {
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
