package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.Config;
import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.github.hhhzzzsss.songplayer.playing.StageMovementPackets;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
public class ClientCommonNetworkHandlerMixin {
    @Shadow
    protected Connection connection;

    @Inject(at = @At("HEAD"), method = "send(Lnet/minecraft/network/protocol/Packet;)V", cancellable = true)
    private void onSendPacket(Packet<?> packet, CallbackInfo ci) {
        SongHandler songHandler = SongHandler.getInstance();
        Stage lastStage = songHandler.lastStage;

        if (!songHandler.isIdle() && packet instanceof ServerboundMovePlayerPacket) {
            if (StageMovementPackets.isHandlingServerPositionCorrection(connection)) return;
            if (lastStage != null) {
                // Only copy player rotation if rotate is not enabled, and if the player allows head movement.
                // Without head movement nothing is sent here: the server keeps the stage position and the last look.
                if (!Config.getConfig().rotate && Config.getConfig().headMovement) {
                    StageMovementPackets.sendStageMovement(connection, lastStage.position,
                            SongPlayer.MC.player.getYRot(), SongPlayer.MC.player.getXRot());
                    if (songHandler.fakePlayer != null) {
                        songHandler.fakePlayer.copyStagePosAndPlayerLook();
                    }
                }
            }
            ci.cancel(); // Default movement packet is always cancelled if song is playing
        }
        else if (packet instanceof ServerboundPlayerInputPacket) {
            // Update fakePlayer crouching
            Input input = ((ServerboundPlayerInputPacket) packet).input();
            if (songHandler.fakePlayer != null) {
                if (input.shift()) {
                    songHandler.fakePlayer.setShiftKeyDown(true);
                    songHandler.fakePlayer.setPose(Pose.CROUCHING);
                }
                else {
                    songHandler.fakePlayer.setShiftKeyDown(false);
                    songHandler.fakePlayer.setPose(Pose.STANDING);
                }
            }
        }
    }
}
