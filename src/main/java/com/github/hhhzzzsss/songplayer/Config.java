package com.github.hhhzzzsss.songplayer;

import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.google.gson.Gson;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
    private static Config config = null;

    public static final Path CONFIG_FILE = SongPlayer.SONGPLAYER_DIR.resolve("config.json");
    private static final Gson gson = new Gson();

    public String prefix = "$";
    public String creativeCommand = "gamemode creative";
    public String survivalCommand = "gamemode survival";
    public boolean showFakePlayer = false;
    public boolean useBossBar = false;
    public boolean loopPlaylists = false;
    public boolean shufflePlaylists = false;
    public Stage.StageType stageType = Stage.StageType.DEFAULT;
    public boolean swing = false;
    public boolean rotate = false;
    public boolean headMovement = true;   // false: the server never sees you turn your head while a song plays
    public int velocityThreshold = 0;
    public int maxSimultaneousNotes = 247; // 0 disables the limit
    // Song rendering
    public boolean octaveFolding = true;   // notes out of range are moved by octaves instead of being dropped
    public boolean extendedDrums = true;   // drum sounds outside General MIDI's standard kit are played too
    public boolean sustain = false;        // long notes are repeated until they are released
    public int sustainInterval = 0;        // ms between repeats of held notes, 0 = automatic
    // Servers
    public int maxPacketsPerSecond = 0;    // limit of block hit packets sent per second while playing, 0 = no limit
    public boolean doAnnouncement = false;
    public String announcementMessage = "&6Now playing: &3[name]";
    public double breakSpeed = 40.0;
    public double placeSpeed = 20.0;
    public boolean autoCleanup = false;
    public boolean survivalOnly = false;
    public boolean noNbt = false;          // build the stage with plain items (no NBT) and tune noteblocks by clicking
    public boolean flightNoclip = false;

    public static Config getConfig() {
        if (config == null) {
            config = new Config();
            try {
                if (Files.exists(CONFIG_FILE)) {
                    loadConfig();
                }
                else {
                    saveConfig();
                }
            }
            catch (IOException e) {
                e.printStackTrace();
            }
        }
        return config;
    }

    public static void loadConfig() throws IOException {
        BufferedReader reader = Files.newBufferedReader(CONFIG_FILE);
        config = gson.fromJson(reader, Config.class);
        reader.close();
    }

    public static void saveConfig() throws IOException {
        BufferedWriter writer = Files.newBufferedWriter(CONFIG_FILE);
        writer.write(gson.toJson(config));
        writer.close();
    }

    public static void saveConfigWithErrorHandling() {
        try {
            Config.saveConfig();
        }
        catch (IOException e) {
            if (SongPlayer.MC.level != null) {
                Util.showChatMessage("§cFailed to save config file");
            }
            e.printStackTrace();
        }
    }
}
