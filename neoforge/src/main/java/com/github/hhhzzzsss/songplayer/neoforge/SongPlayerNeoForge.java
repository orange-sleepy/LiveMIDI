package com.github.hhhzzzsss.songplayer.neoforge;

import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.github.hhhzzzsss.songplayer.gui.ConfigScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

/** NeoForge entry point. */
@Mod(value = "livemidi", dist = Dist.CLIENT)
public class SongPlayerNeoForge {
	public SongPlayerNeoForge(ModContainer container) {
		SongPlayer.init();
		// The "Config" button in the mod list
		container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new ConfigScreen(parent));
		NeoForge.EVENT_BUS.addListener(GameShuttingDownEvent.class, event -> SongPlayer.onClientStopping());
	}
}
