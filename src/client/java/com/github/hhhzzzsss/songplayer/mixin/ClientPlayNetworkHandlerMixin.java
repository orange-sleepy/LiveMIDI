package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.SongPlayer;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerAbilitiesS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.orangeness.livemidi.client.command.LiveMidiChatCommandProcessor;
import xyz.orangeness.livemidi.client.LiveMidiController;
import xyz.orangeness.livemidi.client.playing.LiveSongPlayer;

@Mixin(ClientPlayNetworkHandler.class)
public class ClientPlayNetworkHandlerMixin {
	@Inject(at = @At("HEAD"), method = "sendChatMessage(Ljava/lang/String;)V", cancellable = true)
	private void onSendChatMessage(String content, CallbackInfo ci) {
		if (LiveMidiChatCommandProcessor.processChatMessage(content)) {
			ci.cancel();
		}
	}

	@Inject(at = @At("TAIL"), method = "onGameJoin(Lnet/minecraft/network/packet/s2c/play/GameJoinS2CPacket;)V")
	private void onGameJoin(GameJoinS2CPacket packet, CallbackInfo ci) {
		LiveMidiController.getInstance().stopForWorldChange();
	}

	@Inject(at = @At("TAIL"), method = "onPlayerRespawn(Lnet/minecraft/network/packet/s2c/play/PlayerRespawnS2CPacket;)V")
	private void onPlayerRespawn(PlayerRespawnS2CPacket packet, CallbackInfo ci) {
		LiveMidiController.getInstance().stopForWorldChange();
	}

	@Inject(at = @At("TAIL"), method = "onPlayerPositionLook(Lnet/minecraft/network/packet/s2c/play/PlayerPositionLookS2CPacket;)V")
	private void onPlayerPositionLook(PlayerPositionLookS2CPacket packet, CallbackInfo ci) {
		LiveSongPlayer liveSongPlayer = LiveSongPlayer.getInstance();
		if (!liveSongPlayer.isSessionActive() || liveSongPlayer.getLastStage() == null || SongPlayer.MC.player == null) {
			return;
		}

		ClientPlayerEntity player = SongPlayer.MC.player;
		Vec3d stageOriginBottomCenter = liveSongPlayer.getLastStage().getOriginBottomCenter();
		boolean xRelative = packet.relatives().contains(PositionFlag.X);
		boolean yRelative = packet.relatives().contains(PositionFlag.Y);
		boolean zRelative = packet.relatives().contains(PositionFlag.Z);
		double dx = xRelative ? packet.change().position().getX() : player.getX() - stageOriginBottomCenter.getX();
		double dy = yRelative ? packet.change().position().getY() : player.getY() - stageOriginBottomCenter.getY();
		double dz = zRelative ? packet.change().position().getZ() : player.getZ() - stageOriginBottomCenter.getZ();
		double distanceSquared = dx * dx + dy * dy + dz * dz;

		if (distanceSquared > 9.0) {
			player.refreshPositionAndAngles(
					xRelative ? stageOriginBottomCenter.getX() + dx : player.getX(),
					yRelative ? stageOriginBottomCenter.getY() + dy : player.getY(),
					zRelative ? stageOriginBottomCenter.getZ() + dz : player.getZ(),
					player.getYaw(),
					player.getPitch()
			);
			LiveMidiController.getInstance().notifyServerMoved();
			LiveMidiController.getInstance().stopForWorldChange();
		} else {
			liveSongPlayer.getLastStage().movePlayerToStagePosition();
		}
	}

	@Inject(at = @At("TAIL"), method = "onPlayerAbilities(Lnet/minecraft/network/packet/s2c/play/PlayerAbilitiesS2CPacket;)V")
	private void onPlayerAbilities(PlayerAbilitiesS2CPacket packet, CallbackInfo ci) {
		LiveSongPlayer liveSongPlayer = LiveSongPlayer.getInstance();
		if (liveSongPlayer.isSessionActive() && SongPlayer.MC.player != null) {
			SongPlayer.MC.player.getAbilities().allowFlying = true;
			SongPlayer.MC.player.getAbilities().flying = liveSongPlayer.wasFlying;
		}
	}

	@Inject(at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;setVelocityClient(Lnet/minecraft/util/math/Vec3d;)V"), method = "onEntityVelocityUpdate", cancellable = true)
	private void onEntityVelocityUpdate(EntityVelocityUpdateS2CPacket packet, CallbackInfo ci) {
		if (LiveSongPlayer.getInstance().isSessionActive() && SongPlayer.MC.player != null && packet.getEntityId() == SongPlayer.MC.player.getId()) {
			ci.cancel();
		}
	}
}
