package com.github.hhhzzzsss.songplayer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.WorldSavePath;

public final class Util {
	private static final MinecraftClient MC = MinecraftClient.getInstance();

	private Util() {
	}

	public static String getWorldName() {
		return MC.world.getRegistryKey().getValue().toString();
	}

	public static String getServerIdentifier() {
		if (MC.isInSingleplayer()) {
			return "local;" + MC.getServer().getSavePath(WorldSavePath.ROOT).getParent().getFileName();
		}
		return "remote;" + MC.getCurrentServerEntry().address;
	}

	public static void showChatMessage(String message) {
		if (MC.player != null) {
			MC.player.sendMessage(Text.literal(message), false);
		}
	}

	public static void showChatMessage(Text text) {
		if (MC.player != null) {
			MC.player.sendMessage(text, false);
		}
	}

	public static void showActionBar(Text text) {
		if (MC.player != null) {
			MC.player.sendMessage(text, true);
		}
	}

	public static void sendChatMessage(String message) {
		if (MC.player != null) {
			MC.player.networkHandler.sendChatMessage(message);
		}
	}

	public static void sendCommand(String command) {
		if (MC.player != null) {
			MC.player.networkHandler.sendChatCommand(command);
		}
	}
}
