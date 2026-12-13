package com.github.hhhzzzsss.songplayer.playing;

import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.github.hhhzzzsss.songplayer.song.Note;
import com.github.hhhzzzsss.songplayer.song.Song;

import java.util.Arrays;

/**
 * The copper trumpet noteblock instruments only exist since Minecraft 26.1 (protocol 775). When connected to an older
 * server (through ViaFabricPlus for instance) they are not available, so they must not be used.
 */
public final class CopperSupport {
    public static final int FIRST_PROTOCOL_WITH_COPPER = 775;
    private static final int SNAPSHOT_FLAG = 0x40000000;

    private CopperSupport() {}

    private static long cachedAt = 0;
    private static boolean cachedValue = true;

    public static synchronized boolean isSupported() {
        long now = System.currentTimeMillis();
        if (now - cachedAt < 1000) return cachedValue;
        cachedValue = computeSupported();
        cachedAt = now;
        return cachedValue;
    }

    private static boolean computeSupported() {
        try {
            var mc = SongPlayer.MC;
            if (mc.hasSingleplayerServer()) return true;
            int protocol = getServerProtocol();
            if (protocol <= 0) return true; // unknown: assume supported
            if ((protocol & SNAPSHOT_FLAG) != 0) return true; // snapshot protocols can't be compared, assume recent
            return protocol >= FIRST_PROTOCOL_WITH_COPPER;
        } catch (Throwable t) {
            return true;
        }
    }

    /** The protocol version of the server we are connected to, or -1 if unknown. */
    public static int getServerProtocol() {
        // ViaFabricPlus knows the real server version when the client is translating packets
        try {
            Class<?> via = Class.forName("com.viaversion.viafabricplus.ViaFabricPlus");
            Object impl = via.getMethod("getImpl").invoke(null);
            Object version = impl.getClass().getMethod("getTargetVersion").invoke(impl);
            return (int) version.getClass().getMethod("getVersion").invoke(version);
        } catch (Throwable ignored) {
        }
        // Otherwise use the version the server reported in the server list
        var server = SongPlayer.MC.getCurrentServer();
        if (server != null && server.protocol > 0) return server.protocol;
        return -1;
    }

    /** Replaces copper trumpet notes by the closest instrument that exists everywhere. Returns the number of notes changed. */
    public static int removeCopperNotes(Song song) {
        int changed = 0;
        for (Note note : song.notes) {
            int instrument = note.noteId / 25;
            int pitch = note.noteId % 25;
            int replacement;
            switch (instrument) {
                case 16: // trumpet (F#3 base, like harp)
                case 17: // exposed trumpet
                    replacement = 13; // bit has the same range
                    break;
                case 18: // oxidized trumpet
                case 19: // weathered trumpet (F#2 base, like guitar)
                    replacement = 7; // guitar has the same range
                    break;
                default:
                    continue;
            }
            note.noteId = replacement * 25 + pitch;
            changed++;
        }
        if (changed > 0) {
            Arrays.fill(song.requiredNotes, false);
            for (Note note : song.notes) song.requiredNotes[note.noteId] = true;
        }
        return changed;
    }
}
