package com.github.hhhzzzsss.songplayer;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;

import java.nio.file.Path;

public final class SongPlayer {
	public static final MinecraftClient MC = MinecraftClient.getInstance();
	public static final int NOTEBLOCK_BASE_ID = Block.getRawIdFromState(Blocks.NOTE_BLOCK.getDefaultState()) - 1;
	public static final Path LIVEMIDI_DIR = Path.of("LiveMIDI");

	private SongPlayer() {
	}
}
