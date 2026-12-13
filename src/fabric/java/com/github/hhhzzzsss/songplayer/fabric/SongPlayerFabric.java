package com.github.hhhzzzsss.songplayer.fabric;

import com.github.hhhzzzsss.songplayer.SongPlayer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

/** Fabric entry point. */
public class SongPlayerFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		SongPlayer.init();
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> SongPlayer.onClientStopping());
	}
}
