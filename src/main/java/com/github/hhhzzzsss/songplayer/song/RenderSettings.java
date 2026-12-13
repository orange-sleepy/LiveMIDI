package com.github.hhhzzzsss.songplayer.song;

import com.github.hhhzzzsss.songplayer.Config;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Settings that change how songs are converted to noteblocks. The ones in Config are saved; transpose, speed and the
 * channel settings only last for the session. Changing them affects the next song loaded (use replay to hear the
 * difference on the current one).
 */
public final class RenderSettings {
    private RenderSettings() {}

    // Session settings
    public static int transpose = 0;           // semitones, for melodic notes
    public static double speed = 1.0;          // playback speed factor
    /** MIDI channel (1-16) -> "mute" or the name of a noteblock instrument (Instrument enum, lowercase) */
    public static final Map<Integer, String> channelOverrides = new HashMap<>();

    // Statistics of the last conversion, to compare the settings
    public static class Stats {
        public int folded;      // notes brought back into range by moving them by octaves
        public int extraDrums;  // drum notes that only the extended drum kit can play
        public int sustain;     // notes added to hold long notes
        public int muted;       // notes of muted channels
        public int lost;        // notes that still couldn't be played
    }
    public static Stats lastStats = new Stats();

    // Saved settings, with safe defaults when the config can't be read
    public static boolean octaveFolding() {
        try { return Config.getConfig().octaveFolding; } catch (Throwable t) { return true; }
    }
    public static boolean extendedDrums() {
        try { return Config.getConfig().extendedDrums; } catch (Throwable t) { return true; }
    }
    public static boolean sustain() {
        try { return Config.getConfig().sustain; } catch (Throwable t) { return false; }
    }
    /** Milliseconds between the repeats of a held note, 0 = automatic (just before the sound ends). */
    public static int sustainInterval() {
        try { return Config.getConfig().sustainInterval; } catch (Throwable t) { return 0; }
    }

    /** The noteblock instrument forced on a MIDI channel (0-15), or null. */
    public static Instrument channelInstrument(int channel) {
        String v = channelOverrides.get(channel + 1);
        if (v == null || v.equals("mute")) return null;
        try {
            return Instrument.valueOf(v.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static boolean channelMuted(int channel) {
        return "mute".equals(channelOverrides.get(channel + 1));
    }

    /** Puts a pitch (0-24 relative to the instrument) back into range by octaves. */
    public static int foldIntoRange(int pitch) {
        while (pitch < 0) pitch += 12;
        while (pitch > 24) pitch -= 12;
        return pitch;
    }
}
