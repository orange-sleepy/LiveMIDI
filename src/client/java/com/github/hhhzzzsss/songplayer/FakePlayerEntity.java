package com.github.hhhzzzsss.songplayer;

import com.github.hhhzzzsss.songplayer.mixin.ClientPlayNetworkHandlerAccessor;
import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import xyz.orangeness.livemidi.client.playing.LiveSongPlayer;

import java.util.UUID;

public class FakePlayerEntity extends OtherClientPlayerEntity {
	public static final UUID FAKE_PLAYER_UUID = UUID.randomUUID();

	ClientPlayerEntity player = SongPlayer.MC.player;
	ClientWorld world = SongPlayer.MC.world;

	public FakePlayerEntity() {
		super(SongPlayer.MC.world, getProfile());

		copyStagePosAndPlayerLook();
		getInventory().clone(player.getInventory());

		Byte playerModel = player.getDataTracker().get(PlayerEntity.PLAYER_MODE_CUSTOMIZATION_ID);
		getDataTracker().set(PlayerEntity.PLAYER_MODE_CUSTOMIZATION_ID, playerModel);

		headYaw = player.headYaw;
		bodyYaw = player.bodyYaw;

		if (player.isSneaking()) {
			setSneaking(true);
			setPose(EntityPose.CROUCHING);
		}

		noClip = true;
		setNoGravity(true);
		world.addEntity(this);
	}

	public void resetPlayerPosition() {
		player.refreshPositionAndAngles(getX(), getY(), getZ(), getYaw(), getPitch());
	}

	public void copyStagePosAndPlayerLook() {
		Stage lastStage = LiveSongPlayer.getInstance().getLastStage();
		if (lastStage != null) {
			refreshPositionAndAngles(lastStage.position.getX() + 0.5, lastStage.position.getY(), lastStage.position.getZ() + 0.5, player.getYaw(), player.getPitch());
			headYaw = player.headYaw;
		} else {
			copyPositionAndRotation(player);
		}
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean collidesWith(Entity other) {
		return false;
	}

	private static GameProfile getProfile() {
		GameProfile sourceProfile = SongPlayer.MC.player.getGameProfile();
		GameProfile profile = new GameProfile(FAKE_PLAYER_UUID, sourceProfile.name(), sourceProfile.properties());
		PlayerListEntry playerListEntry = new PlayerListEntry(sourceProfile, false);
		((ClientPlayNetworkHandlerAccessor) SongPlayer.MC.getNetworkHandler()).getPlayerListEntries().put(FAKE_PLAYER_UUID, playerListEntry);
		return profile;
	}
}
