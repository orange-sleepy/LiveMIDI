package com.github.hhhzzzsss.songplayer.forge;

import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.github.hhhzzzsss.songplayer.gui.ConfigScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** Forge entry point (also used by NeoForge 1.20.1). */
@Mod("livemidi")
public class SongPlayerForge {
	public SongPlayerForge() {
		if (FMLEnvironment.dist != Dist.CLIENT) return;
		SongPlayer.init();
		// The "Config" button in the mod list
		ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
				() -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> new ConfigScreen(parent)));
		MinecraftForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> SongPlayer.onClientStopping());
	}
}
