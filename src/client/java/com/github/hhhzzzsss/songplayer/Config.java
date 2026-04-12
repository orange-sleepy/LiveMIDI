package com.github.hhhzzzsss.songplayer;

import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.google.gson.Gson;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Config {
	private static Config config;
	private static final Gson GSON = new Gson();
	public static final Path CONFIG_FILE = SongPlayer.LIVEMIDI_DIR.resolve("config.json");

	public Stage.StageType stageType = Stage.StageType.DEFAULT;
	public boolean survivalOnly = false;
	public boolean swing = false;
	public boolean rotate = false;
	public boolean showFakePlayer = false;
	public boolean flightNoclip = false;
	public int velocityThreshold = 0;
	public double breakSpeed = 80.0;
	public double placeSpeed = 80.0;
	public boolean autoSwitchGameModes = true;
	public String creativeCommand = "gamemode creative";
	public String survivalCommand = "gamemode survival";
	public String selectedMidiDevice = "";
	public String language = "en";

	private Config() {
	}

	public static Config getConfig() {
		if (config == null) {
			config = new Config();
			try {
				Files.createDirectories(SongPlayer.LIVEMIDI_DIR);
				if (Files.exists(CONFIG_FILE)) {
					loadConfig();
				} else {
					saveConfig();
				}
			} catch (IOException e) {
				e.printStackTrace();
			}
		}

		return config;
	}

	public static void loadConfig() throws IOException {
		try (BufferedReader reader = Files.newBufferedReader(CONFIG_FILE)) {
			config = GSON.fromJson(reader, Config.class);
		}
	}

	public static void saveConfig() throws IOException {
		try (BufferedWriter writer = Files.newBufferedWriter(CONFIG_FILE)) {
			writer.write(GSON.toJson(config));
		}
	}

	public static void saveConfigWithErrorHandling() {
		try {
			saveConfig();
		} catch (IOException e) {
			if (SongPlayer.MC.player != null) {
				Util.showChatMessage("Impossible d'enregistrer la configuration LiveMIDI.");
			}
			e.printStackTrace();
		}
	}
}
