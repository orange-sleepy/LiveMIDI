package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.Config;
import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.github.hhhzzzsss.songplayer.playing.Stage;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.PlayerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.orangeness.livemidi.client.playing.LiveSongPlayer;

@Mixin(ClientCommonNetworkHandler.class)
public class ClientCommonNetworkHandlerMixin {
	@Shadow
	private final ClientConnection connection;

	public ClientCommonNetworkHandlerMixin() {
		connection = null;
	}

	@Inject(at = @At("HEAD"), method = "sendPacket(Lnet/minecraft/network/packet/Packet;)V", cancellable = true)
	private void onSendPacket(Packet<?> packet, CallbackInfo ci) {
		LiveSongPlayer liveSongPlayer = LiveSongPlayer.getInstance();
		Stage lastStage = liveSongPlayer.getLastStage();

		if (liveSongPlayer.isSessionActive() && packet instanceof PlayerMoveC2SPacket) {
			if (lastStage != null && SongPlayer.MC.player != null) {
				if (!Config.getConfig().rotate) {
					connection.send(new PlayerMoveC2SPacket.Full(
							lastStage.position.getX() + 0.5,
							lastStage.position.getY(),
							lastStage.position.getZ() + 0.5,
							SongPlayer.MC.player.getYaw(),
							SongPlayer.MC.player.getPitch(),
							true,
							false
					));
					liveSongPlayer.copyFakePlayerStagePositionAndLook();
				}
			}
			ci.cancel();
		} else if (packet instanceof PlayerInputC2SPacket inputPacket) {
			PlayerInput input = inputPacket.input();
			liveSongPlayer.setFakePlayerSneaking(input.sneak());
		}
	}
}
