package com.github.hhhzzzsss.songplayer.forge;

import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.github.hhhzzzsss.songplayer.gui.ConfigScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigGuiHandler;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** Forge entry point. */
@Mod("livemidi")
public class SongPlayerForge {
	public SongPlayerForge() {
		if (FMLEnvironment.dist != Dist.CLIENT) return;
		SongPlayer.init();
		// The "Config" button in the mod list
		ModLoadingContext.get().registerExtensionPoint(ConfigGuiHandler.ConfigGuiFactory.class,
				() -> new ConfigGuiHandler.ConfigGuiFactory((minecraft, parent) -> new ConfigScreen(parent)));
		// Forge 1.18.2 has no game shutdown event: close the MIDI device when the JVM exits
		Runtime.getRuntime().addShutdownHook(new Thread(SongPlayer::onClientStopping, "LiveMIDI shutdown"));
	}
}
