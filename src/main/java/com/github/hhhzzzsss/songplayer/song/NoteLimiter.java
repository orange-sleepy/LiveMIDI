package com.github.hhhzzzsss.songplayer.song;

import com.github.hhhzzzsss.songplayer.Config;

import java.util.ArrayList;

/**
 * Minecraft can only play a limited number of sounds at once (247). When a song asks for more,
 * the extra sounds are simply not played, which cuts random notes. This limits the number of
 * sounds ringing at the same time with a sliding window, and when it has to drop something it
 * shares the slots fairly between the notes that are ringing, so every spammed note is slowed down
 * evenly and notes that don't spam are never touched.
 */
public class NoteLimiter {
    public static final int DEFAULT_MAX = 247;

    // Length in milliseconds of each instrument's sound file (measured from the game's assets), indexed by instrument id
    private static final double[] BASE_DURATION = {
            563,  // HARP        harp.ogg
            122,  // BASEDRUM    bd.ogg
            57,   // SNARE       snare.ogg
            60,   // HAT         hat.ogg
            500,  // BASS        bass.ogg
            615,  // FLUTE       flute.ogg
            436,  // BELL        bell.ogg
            567,  // GUITAR      guitar.ogg
            1103, // CHIME       icechime.ogg
            138,  // XYLOPHONE   xylobone.ogg
            584,  // IRON_XYLOPHONE
            170,  // COW_BELL    cow_bell.ogg
            428,  // DIDGERIDOO  didgeridoo.ogg
            380,  // BIT         bit.ogg
            464,  // BANJO       banjo.ogg
            646,  // PLING       pling.ogg
            277,  // TRUMPET            trumpet.ogg
            324,  // TRUMPET_EXPOSED    trumpet_exposed.ogg
            313,  // TRUMPET_OXIDIZED   trumpet_oxidized.ogg
            280,  // TRUMPET_WEATHERED  trumpet_weathered.ogg
    };
    // A noteblock hit several times during the same server tick only makes one sound
    private static final long MERGE_WINDOW = 50;
    // The sound engine only frees a finished sound on its next tick
    private static final double ENGINE_SLACK = 60;

    /** Estimated time a note keeps a sound slot busy. Noteblock pitch changes playback speed (0.5x to 2x). */
    public static long durationOf(int noteId) {
        int inst = noteId / 25;
        int pitch = noteId % 25;
        double base = inst >= 0 && inst < BASE_DURATION.length ? BASE_DURATION[inst] : 600;
        double rate = Math.pow(2.0, (pitch - 12) / 12.0);
        return (long) (base / rate + ENGINE_SLACK);
    }

    /**
     * Removes notes from the song so that no more than max sounds ring at the same time.
     * @return the number of notes removed
     */
    public static int limit(Song song, int max) {
        return limit(song, max, Config.getConfig().velocityThreshold);
    }

    public static int limit(Song song, int max, int threshold) {
        if (max <= 0) return 0;
        ArrayList<Note> notes = song.notes;
        int n = notes.size();
        if (n <= max) return 0;

        boolean[] dropped = new boolean[n];
        int[] active = new int[max + 1]; // indexes of notes currently ringing
        int activeSize = 0;
        int[] counts = new int[500]; // ringing notes per noteId
        int droppedCount = 0;
        // Arrival times (played or not) of each note within the last duration of its sound = its demand
        java.util.ArrayDeque<Long>[] arrivals = new java.util.ArrayDeque[500];
        int[] entitlement = new int[500];
        int[] demand = new int[500];
        int[] sorted = new int[500];
        long[] lastCounted = new long[500];
        java.util.Arrays.fill(lastCounted, Long.MIN_VALUE / 2);

        for (int i = 0; i < n; i++) {
            Note note = notes.get(i);
            if (note.velocity < threshold) continue; // never played, doesn't count

            // The server merges hits on the same noteblock during one tick into a single sound, so a repeat of
            // the same note less than a tick after one that sounds costs nothing: keep it without using a slot.
            if (note.time - lastCounted[note.noteId] < MERGE_WINDOW) continue;

            // record the demand for this note
            if (arrivals[note.noteId] == null) arrivals[note.noteId] = new java.util.ArrayDeque<>();
            arrivals[note.noteId].addLast(note.time);

            // forget sounds that finished
            int w = 0;
            for (int k = 0; k < activeSize; k++) {
                Note a = notes.get(active[k]);
                if (a.time + durationOf(a.noteId) > note.time) {
                    active[w++] = active[k];
                } else {
                    counts[a.noteId]--;
                }
            }
            activeSize = w;

            // When slots are getting scarce, every note is entitled to a fair share of them (max-min fairness over
            // each note's demand = how many copies of it the song asks for within one sound length). A note below
            // its entitlement is always admitted if a slot is free; a note at or above it is only admitted if slots
            // remain after the entitlement of the other notes is reserved. So when several notes are spammed, each
            // one is slowed down instead of one being sacrificed, and notes that don't need much are never touched.
            // Nothing already admitted is removed afterwards.
            boolean admit;
            if (activeSize >= max) {
                admit = false;
            } else if (activeSize < max * 3 / 4) {
                admit = true;
            } else {
                int n2 = 0;
                int totalDemand = 0;
                for (int id = 0; id < 500; id++) {
                    java.util.ArrayDeque<Long> q = arrivals[id];
                    if (q == null) { demand[id] = 0; continue; }
                    long dur = durationOf(id);
                    while (!q.isEmpty() && q.peekFirst() + dur <= note.time) q.pollFirst();
                    demand[id] = q.size();
                    if (demand[id] > 0) {
                        sorted[n2++] = demand[id];
                        totalDemand += demand[id];
                    }
                }
                if (totalDemand <= max) {
                    admit = true;
                } else {
                    // water level: largest L such that sum(min(demand, L)) <= max
                    java.util.Arrays.sort(sorted, 0, n2);
                    int remaining = max;
                    int level = 0;
                    for (int k = 0; k < n2; k++) {
                        int left = n2 - k;
                        int each = remaining / left;
                        if (sorted[k] <= each) {
                            remaining -= sorted[k];
                            level = sorted[k];
                        } else {
                            level = each;
                            break;
                        }
                    }
                    int own = counts[note.noteId];
                    int ownEntitlement = Math.max(1, Math.min(demand[note.noteId], level));
                    if (own < ownEntitlement) {
                        admit = true;
                    } else {
                        int reserved = 0;
                        for (int id = 0; id < 500; id++) {
                            if (id == note.noteId || demand[id] == 0) continue;
                            int ent = Math.min(demand[id], level);
                            if (counts[id] < ent) reserved += ent - counts[id];
                        }
                        admit = activeSize < max - reserved;
                    }
                }
            }

            if (admit) {
                active[activeSize++] = i;
                counts[note.noteId]++;
                lastCounted[note.noteId] = note.time;
            } else {
                dropped[i] = true;
                droppedCount++;
            }
        }

        if (droppedCount > 0) {
            ArrayList<Note> kept = new ArrayList<>(n - droppedCount);
            java.util.Arrays.fill(song.requiredNotes, false);
            for (int i = 0; i < n; i++) {
                if (!dropped[i]) {
                    Note note = notes.get(i);
                    kept.add(note);
                    song.requiredNotes[note.noteId] = true;
                }
            }
            song.notes = kept;
        }
        return droppedCount;
    }

    /** Highest number of sounds ringing at the same time if every note is played (notes under the velocity threshold are not played). */
    public static int peak(java.util.List<Note> notes, int threshold) {
        java.util.ArrayList<Note> active = new java.util.ArrayList<>();
        long[] lastCounted = new long[500];
        java.util.Arrays.fill(lastCounted, Long.MIN_VALUE / 2);
        int best = 0;
        for (Note note : notes) {
            if (note.velocity < threshold) continue;
            if (note.time - lastCounted[note.noteId] < MERGE_WINDOW) continue; // merged with the previous hit
            lastCounted[note.noteId] = note.time;
            active.removeIf(a -> a.time + durationOf(a.noteId) <= note.time);
            active.add(note);
            best = Math.max(best, active.size());
        }
        return best;
    }
}
