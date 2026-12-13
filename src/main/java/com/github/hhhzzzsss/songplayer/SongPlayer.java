package com.github.hhhzzzsss.songplayer;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;

/** Shared startup code, called by the Fabric and NeoForge entry points. */
public class SongPlayer {
	/**
	 * The game client. NeoForge loads mods before the client exists, so this is set when the client is created
	 * (see MinecraftClientMixin) rather than when this class loads.
	 */
	public static Minecraft MC = Minecraft.getInstance();
	public static final int NOTEBLOCK_BASE_ID = Block.getId(Blocks.NOTE_BLOCK.defaultBlockState())-1;

	public static final Path SONG_DIR = Path.of("songs");
	public static final Path SONGPLAYER_DIR = Path.of("SongPlayer");
	public static final Path PLAYLISTS_DIR = Path.of("SongPlayer/playlists");

	public static void init() {
		if (!Files.exists(SONG_DIR)) {
			Util.createDirectoriesSilently(SONG_DIR);
		}
		if (!Files.exists(SONGPLAYER_DIR)) {
			Util.createDirectoriesSilently(SONGPLAYER_DIR);
		}
		if (!Files.exists(PLAYLISTS_DIR)) {
			Util.createDirectoriesSilently(PLAYLISTS_DIR);
		}

		CommandProcessor.initCommands();
	}

	/** Releases the MIDI device when the game closes, or Java's MIDI thread keeps the game from closing. */
	public static void onClientStopping() {
		com.github.hhhzzzsss.songplayer.playing.LiveMidi.closeAndWait(2000);
	}
}
