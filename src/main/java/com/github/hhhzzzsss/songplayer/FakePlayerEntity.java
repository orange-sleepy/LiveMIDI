package com.github.hhhzzzsss.songplayer;

import com.github.hhhzzzsss.songplayer.mixin.ClientPlayNetworkHandlerAccessor;
import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoPacket;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

public class FakePlayerEntity extends RemotePlayer {
	public static final UUID FAKE_PLAYER_UUID = UUID.randomUUID();

	LocalPlayer player = SongPlayer.MC.player;
	ClientLevel world = SongPlayer.MC.level;
	
	public FakePlayerEntity() {
		super(SongPlayer.MC.level, makeFakeProfile(), null);
		
		copyStagePosAndPlayerLook();
		
		getInventory().replaceWith(player.getInventory());
		
		Byte playerModel = player.getEntityData().get(Player.DATA_PLAYER_MODE_CUSTOMISATION);
		getEntityData().set(Player.DATA_PLAYER_MODE_CUSTOMISATION, playerModel);
		
		yHeadRot = player.yHeadRot;
		yBodyRot = player.yBodyRot;

		if (player.isCrouching()) {
			setShiftKeyDown(true);
			setPose(Pose.CROUCHING);
		}

//		capeX = getX();
//		capeY = getY();
//		capeZ = getZ();
		
		// Since 26.x entity ids are no longer auto-assigned; use a negative id so it never collides with server entities
		setId(allocateClientEntityId(world));
		world.addPlayer(getId(), this);
	}
	
	private static int allocateClientEntityId(ClientLevel world) {
		// Client-created entities no longer receive an ID from their constructor.
		// Use an unused negative ID to avoid replacing a server entity or another mod's fake player.
		for (int id = -1; id < 0; id--) {
			if (world.getEntity(id) == null) {
				return id;
			}
		}
		throw new IllegalStateException("No client-only entity IDs available");
	}

	public void resetPlayerPosition() {
		player.moveTo(getX(), getY(), getZ(), getYRot(), getXRot());
	}
	
	public void copyStagePosAndPlayerLook() {
		Stage lastStage = SongHandler.getInstance().lastStage;
		if (lastStage != null) {
			moveTo(lastStage.position.getX()+0.5, lastStage.position.getY(), lastStage.position.getZ()+0.5, player.getYRot(), player.getXRot());
			yHeadRot = player.yHeadRot;
		}
		else {
			copyPosition(player);
		}
	}

	private static GameProfile makeFakeProfile() {
		GameProfile profile = new GameProfile(FAKE_PLAYER_UUID, SongPlayer.MC.player.getGameProfile().getName());
		profile.getProperties().putAll(SongPlayer.MC.getProfileProperties());
		PlayerInfo playerListEntry = new PlayerInfo(new ClientboundPlayerInfoPacket.PlayerUpdate(SongPlayer.MC.player.getGameProfile(), 0, GameType.SURVIVAL, null, null), null, false);
		((ClientPlayNetworkHandlerAccessor)SongPlayer.MC.getConnection()).getPlayerListEntries().put(FAKE_PLAYER_UUID, playerListEntry);
		return profile;
	}
}
