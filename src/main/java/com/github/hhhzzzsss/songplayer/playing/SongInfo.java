package com.github.hhhzzzsss.songplayer.playing;

import com.github.hhhzzzsss.songplayer.Config;
import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.github.hhhzzzsss.songplayer.Util;
import com.github.hhhzzzsss.songplayer.song.Instrument;
import com.github.hhhzzzsss.songplayer.song.Note;
import com.github.hhhzzzsss.songplayer.song.NoteLimiter;
import com.github.hhhzzzsss.songplayer.song.Song;
import com.github.hhhzzzsss.songplayer.song.SongLoaderThread;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The statistics shown by the songinfo command. */
public class SongInfo {
    /** Loads a song in the background (without playing it) and shows its info when ready. */
    public static void request(String location) {
        SongLoaderThread loader;
        try {
            loader = new SongLoaderThread(location);
        } catch (com.github.hhhzzzsss.songplayer.song.AmbiguousSongException e) {
            Util.showSongChoices(e.query, e.candidates, "songInfo");
            return;
        } catch (IOException e) {
            Util.showChatMessage("§cFailed to load song: §4" + e.getMessage());
            return;
        }
        Util.showChatMessage("§6Analyzing §3" + (loader.matchedFile != null ? loader.matchedFile : location));
        loader.start();
        Thread waiter = new Thread(() -> {
            try {
                loader.join();
            } catch (InterruptedException e) {
                return;
            }
            SongPlayer.MC.execute(() -> {
                if (loader.exception != null) {
                    Util.showChatMessage("§cFailed to load song: §4" + loader.exception.getMessage());
                } else if (loader.song != null) {
                    show(loader.song, false);
                }
            });
        }, "SongPlayer-songinfo");
        waiter.setDaemon(true);
        waiter.start();
    }

    /**
     * @param limiterApplied true if the song already went through the simultaneous notes limit (it is playing)
     */
    public static void show(Song song, boolean limiterApplied) {
        int threshold = Config.getConfig().velocityThreshold;
        int max = Config.getConfig().maxSimultaneousNotes;

        List<Note> notes = song.notes;
        int total = limiterApplied && song.originalNoteCount >= 0 ? song.originalNoteCount : notes.size();

        long length = song.length;
        if (!notes.isEmpty()) length = Math.max(length, notes.get(notes.size() - 1).time);

        // How many notes the limit removes
        int removed;
        int peakAfter;
        if (limiterApplied) {
            removed = song.notesRemovedByLimiter;
            peakAfter = NoteLimiter.peak(notes, threshold);
        } else if (max > 0) {
            Song copy = new Song(song.name);
            copy.notes = new ArrayList<>(notes);
            removed = NoteLimiter.limit(copy, max, threshold);
            peakAfter = NoteLimiter.peak(copy.notes, threshold);
        } else {
            removed = 0;
            peakAfter = 0;
        }
        List<Note> kept = notes;
        int peakBefore = limiterApplied ? song.peakBeforeLimiter : NoteLimiter.peak(notes, threshold);

        // Noteblocks needed and instruments used
        boolean[] needed = new boolean[500];
        int[] perInstrument = new int[20];
        int copperNotes = 0;
        for (Note n : kept) {
            needed[n.noteId] = true;
            int inst = n.noteId / 25;
            if (inst < perInstrument.length) perInstrument[inst]++;
            if (inst >= 16) copperNotes++;
        }
        int noteblocks = 0;
        for (boolean b : needed) if (b) noteblocks++;

        // Notes per second: average and busiest second
        int busiest = 0;
        int lo = 0;
        for (int hi = 0; hi < kept.size(); hi++) {
            while (kept.get(hi).time - kept.get(lo).time >= 1000) lo++;
            busiest = Math.max(busiest, hi - lo + 1);
        }
        double average = length > 0 ? kept.size() * 1000.0 / length : 0;

        Util.showChatMessage("§6Song info: §3" + song.name);
        Util.showChatMessage("§6Length: §3" + Util.formatTime(length) + " §6| Notes: §3" + total
                + (removed > 0 ? " §6(§3" + (total - removed) + " §6played)" : ""));
        Util.showChatMessage("§6Noteblocks needed: §3" + noteblocks + " §6| Notes per second: avg §3"
                + String.format("%.1f", average) + " §6, max §3" + busiest);
        if (peakBefore >= 0) {
            Util.showChatMessage("§6Sounds at the same time: peak §3" + peakBefore
                    + (max > 0 ? " §6(limit §3" + max + "§6)" : " §6(no limit)"));
        }
        if (max > 0) {
            if (removed > 0) {
                Util.showChatMessage("§6Excess notes reduced by limit: §c" + removed
                        + " §6(§c" + String.format("%.1f", 100.0 * removed / Math.max(1, total)) + "%§6)"
                        + (peakAfter > 0 ? " §6| peak after: §3" + peakAfter : ""));
            } else {
                Util.showChatMessage("§6The limit of §3" + max + " §6simultaneous sounds is never reached");
            }
        }

        // Main instruments
        Map<Integer, String> sorted = new TreeMap<>((a, b) -> perInstrument[b] != perInstrument[a] ? perInstrument[b] - perInstrument[a] : a - b);
        for (int i = 0; i < perInstrument.length; i++) {
            if (perInstrument[i] > 0) sorted.put(i, Instrument.getInstrumentFromId(i).name().toLowerCase());
        }
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Map.Entry<Integer, String> e : sorted.entrySet()) {
            if (shown++ == 5) break;
            if (sb.length() > 0) sb.append("§6, ");
            sb.append("§3").append(e.getValue()).append(" §6").append(perInstrument[e.getKey()]);
        }
        if (sb.length() > 0) Util.showChatMessage("§6Instruments: " + sb);
        if (copperNotes > 0) {
            Util.showChatMessage("§6Copper trumpet notes: §3" + copperNotes
                    + (CopperSupport.isSupported() ? "" : " §c(this Minecraft version has no copper trumpets, they will be replaced)"));
        }
    }
}
