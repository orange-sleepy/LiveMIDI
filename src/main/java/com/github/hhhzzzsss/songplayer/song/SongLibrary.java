package com.github.hhhzzzsss.songplayer.song;

import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Favorite songs and play history, saved in the SongPlayer folder. Songs are stored by their path in the songs folder. */
public final class SongLibrary {
    private static final Path FAVORITES_FILE = SongPlayer.SONGPLAYER_DIR.resolve("favorites.json");
    private static final Path HISTORY_FILE = SongPlayer.SONGPLAYER_DIR.resolve("history.json");
    private static final int HISTORY_SIZE = 50;
    private static final Gson GSON = new Gson();

    private static LinkedHashSet<String> favorites;
    private static List<String> history; // most recent first

    private SongLibrary() {}

    /** The name of a song file inside the songs folder ("folder/song.mid"), or null if it isn't in it. */
    public static String nameOf(Path file) {
        if (file == null) return null;
        try {
            Path rel = SongPlayer.SONG_DIR.toAbsolutePath().normalize().relativize(file.toAbsolutePath().normalize());
            if (rel.startsWith("..")) return null;
            return rel.toString().replace('\\', '/');
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static synchronized LinkedHashSet<String> favorites() {
        if (favorites == null) favorites = new LinkedHashSet<>(load(FAVORITES_FILE));
        return favorites;
    }

    public static synchronized List<String> history() {
        if (history == null) history = new ArrayList<>(load(HISTORY_FILE));
        return history;
    }

    /** Adds or removes a favorite; returns true if it is now a favorite. */
    public static synchronized boolean toggleFavorite(String name) {
        boolean now;
        if (favorites().remove(name)) {
            now = false;
        } else {
            favorites().add(name);
            now = true;
        }
        save(FAVORITES_FILE, new ArrayList<>(favorites()));
        return now;
    }

    public static synchronized void addToHistory(String name) {
        if (name == null) return;
        List<String> h = history();
        h.remove(name);
        h.add(0, name);
        while (h.size() > HISTORY_SIZE) h.remove(h.size() - 1);
        save(HISTORY_FILE, h);
    }

    /** Whether a saved song still exists in the songs folder. */
    public static boolean exists(String name) {
        return Files.isRegularFile(SongPlayer.SONG_DIR.resolve(name));
    }

    private static List<String> load(Path file) {
        try {
            if (!Files.exists(file)) return new ArrayList<>();
            List<String> list = GSON.fromJson(Files.readString(file), new TypeToken<List<String>>() {}.getType());
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static void save(Path file, List<String> list) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(list));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
