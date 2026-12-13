package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.Config;
import net.minecraft.client.CommandHistory;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft only keeps "/" commands in the chat history after leaving a world (command_history.txt).
 * LiveMIDI commands start with their own prefix ("$" by default), so they are saved there too.
 */
@Mixin(ChatComponent.class)
public class ChatHistoryMixin {
    @Shadow
    @Final
    private CommandHistory commandHistory;

    @Inject(at = @At("TAIL"), method = "addRecentChat(Ljava/lang/String;)V")
    private void onAddRecentChat(String message, CallbackInfo ci) {
        String prefix = Config.getConfig().prefix;
        if (!message.startsWith("/") && !prefix.isEmpty() && message.startsWith(prefix)) {
            commandHistory.addCommand(message);
        }
    }
}
