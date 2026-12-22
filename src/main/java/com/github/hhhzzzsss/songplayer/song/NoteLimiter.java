package com.github.hhhzzzsss.songplayer.song;

import com.github.hhhzzzsss.songplayer.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Minecraft can only play a limited number of sounds at once (247). When a song asks for more,
 * the extra sounds are simply not played, which cuts random notes. This limits the number of
 * sounds ringing at the same time to at most {@code max} without dropping notes prematurely:
 * <ul>
 *   <li>Nothing is dropped while the active count is below {@code max}.</li>
 *   <li>When {@code max} would be exceeded, the most repeated notes are thinned evenly over time
 *       (dropping their most crowded interior copies) instead of cutting whole passages or dropping
 *       single melody/chord notes.</li>
 *   <li>When every ringing note is distinct, sustain repeats and quieter inner notes are thinned
 *       first while preserving the highest melody, lowest bass, and drum accents.</li>
 * </ul>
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

    private static final long[] DURATION_CACHE = new long[500];
    private static final int[] MIDI_PITCH_CACHE = new int[500];
    private static final boolean[] IS_MELODIC_CACHE = new boolean[500];

    static {
        for (int noteId = 0; noteId < 500; noteId++) {
            int inst = noteId / 25;
            int pitch = noteId % 25;
            double base = inst < BASE_DURATION.length ? BASE_DURATION[inst] : 600;
            double rate = Math.pow(2.0, (pitch - 12) / 12.0);
            DURATION_CACHE[noteId] = (long) (base / rate + ENGINE_SLACK);
            boolean melodic = inst != 1 && inst != 2 && inst != 3;
            IS_MELODIC_CACHE[noteId] = melodic;
            MIDI_PITCH_CACHE[noteId] = melodic ? Instrument.getInstrumentFromId(inst).offset + pitch : -1;
        }
    }

    /** Estimated time a note keeps a sound slot busy. Noteblock pitch changes playback speed (0.5x to 2x). */
    public static long durationOf(int noteId) {
        if (noteId >= 0 && noteId < DURATION_CACHE.length) {
            return DURATION_CACHE[noteId];
        }
        int inst = noteId / 25;
        int pitch = noteId % 25;
        double base = inst >= 0 && inst < BASE_DURATION.length ? BASE_DURATION[inst] : 600;
        double rate = Math.pow(2.0, (pitch - 12) / 12.0);
        return (long) (base / rate + ENGINE_SLACK);
    }

    /**
     * Reduces notes in the song so that no more than max sounds ring at the same time.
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
        boolean[] evicted = new boolean[n];
        // Linked list of < MERGE_WINDOW companions attached to an active parent note
        int[] firstChild = new int[n];
        int[] nextSibling = new int[n];
        Arrays.fill(firstChild, -1);
        Arrays.fill(nextSibling, -1);

        // Min-heap of active notes ordered by end time (lazy deletion via evicted[])
        int heapCap = Math.max(64, max * 2);
        int[] heapIdx = new int[heapCap];
        long[] heapEnd = new long[heapCap];
        int heapSize = 0;

        // Active note indices per noteId (always sorted chronologically)
        int[][] byNote = new int[500][];
        int[] byNoteSize = new int[500];
        int[] presentIds = new int[500];
        int[] posInPresent = new int[500];
        Arrays.fill(posInPresent, -1);
        int presentCount = 0;

        // Last time each noteId was heard (before the current active window)
        long[] lastEndedOrPlayed = new long[500];
        Arrays.fill(lastEndedOrPlayed, Long.MIN_VALUE / 2);

        int activeCount = 0;
        int droppedCount = 0;

        for (int i = 0; i < n; i++) {
            Note note = notes.get(i);
            if (note.velocity < threshold) continue; // never played, doesn't count

            int noteId = note.noteId;
            if (noteId < 0 || noteId >= 500) continue;
            long now = note.time;

            // 1. Expire finished sounds from the min-heap
            while (heapSize > 0 && heapEnd[0] <= now) {
                int expiredIdx = heapIdx[0];
                heapSize--;
                if (heapSize > 0) {
                    heapIdx[0] = heapIdx[heapSize];
                    heapEnd[0] = heapEnd[heapSize];
                    siftDown(heapIdx, heapEnd, heapSize, 0);
                }
                if (evicted[expiredIdx]) continue;
                Note exp = notes.get(expiredIdx);
                int expId = exp.noteId;
                removeFromByNote(byNote, byNoteSize, expId, expiredIdx);
                activeCount--;
                if (byNoteSize[expId] == 0) {
                    removePresent(presentIds, posInPresent, expId, --presentCount);
                }
                if (exp.time > lastEndedOrPlayed[expId]) {
                    lastEndedOrPlayed[expId] = exp.time;
                }
            }

            // 2. Server merges hits on the same noteblock during the same tick (< MERGE_WINDOW)
            int sz = byNoteSize[noteId];
            if (sz > 0) {
                int lastIdx = byNote[noteId][sz - 1];
                if (now - notes.get(lastIdx).time < MERGE_WINDOW) {
                    // Attach as a companion of lastIdx; if lastIdx is ever evicted, this companion is dropped with it
                    nextSibling[i] = firstChild[lastIdx];
                    firstChild[lastIdx] = i;
                    continue;
                }
            }

            // 3. Admit the note unconditionally first
            int[] list = byNote[noteId];
            if (list == null) {
                list = new int[4];
                byNote[noteId] = list;
            } else if (sz == list.length) {
                list = Arrays.copyOf(list, list.length * 2);
                byNote[noteId] = list;
            }
            list[sz] = i;
            byNoteSize[noteId] = sz + 1;
            if (posInPresent[noteId] == -1) {
                posInPresent[noteId] = presentCount;
                presentIds[presentCount++] = noteId;
            }
            activeCount++;

            if (heapSize == heapIdx.length) {
                int newCap = heapIdx.length * 2;
                heapIdx = Arrays.copyOf(heapIdx, newCap);
                heapEnd = Arrays.copyOf(heapEnd, newCap);
            }
            heapIdx[heapSize] = i;
            heapEnd[heapSize] = now + DURATION_CACHE[noteId];
            siftUp(heapIdx, heapEnd, heapSize++);

            // 4. Only when we actually exceed max, evict the single most redundant/least impactful note
            if (activeCount > max) {
                int maxCount = 0;
                for (int p = 0; p < presentCount; p++) {
                    int c = byNoteSize[presentIds[p]];
                    if (c > maxCount) maxCount = c;
                }

                int victimNoteId = -1;
                int victimPos = -1;
                int victimIdx = -1;

                if (maxCount >= 2) {
                    // Thin the most repeated noteId(s) evenly over time instead of cutting rare notes
                    double bestScore = Double.POSITIVE_INFINITY;
                    for (int p = 0; p < presentCount; p++) {
                        int id = presentIds[p];
                        int m = byNoteSize[id];
                        if (m != maxCount) continue;
                        int[] arr = byNote[id];
                        double dur = (double) DURATION_CACHE[id];

                        if (m >= 3) {
                            // Prefer dropping the most crowded interior copy so kept notes stay evenly spaced
                            for (int k = 1; k < m - 1; k++) {
                                int idx = arr[k];
                                Note c = notes.get(idx);
                                long resultingGap = notes.get(arr[k + 1]).time - notes.get(arr[k - 1]).time;
                                double score = (resultingGap / dur)
                                        * (0.70 + 0.60 * (c.velocity / 100.0))
                                        * (c.isSustain ? 0.35 : 1.0);
                                if (score < bestScore) {
                                    bestScore = score;
                                    victimNoteId = id;
                                    victimPos = k;
                                    victimIdx = idx;
                                }
                            }
                            // Also consider the newest copy if it is very close or a quiet/sustain repeat
                            int lastIdx = arr[m - 1];
                            Note lastNote = notes.get(lastIdx);
                            long tailGap = 2L * (lastNote.time - notes.get(arr[m - 2]).time);
                            double tailScore = (tailGap / dur)
                                    * (0.70 + 0.60 * (lastNote.velocity / 100.0))
                                    * (lastNote.isSustain ? 0.35 : 1.0);
                            if (tailScore < bestScore) {
                                bestScore = tailScore;
                                victimNoteId = id;
                                victimPos = m - 1;
                                victimIdx = lastIdx;
                            }
                        } else {
                            // m == 2: keep the initial attack and drop the redundant copy unless the first is sustain/much quieter
                            int idx0 = arr[0];
                            int idx1 = arr[1];
                            Note n0 = notes.get(idx0);
                            Note n1 = notes.get(idx1);
                            int pickPos;
                            if (n0.isSustain != n1.isSustain) {
                                pickPos = n0.isSustain ? 0 : 1;
                            } else if (n0.velocity + 15 < n1.velocity) {
                                pickPos = 0;
                            } else {
                                pickPos = 1;
                            }
                            int idx = arr[pickPos];
                            Note c = notes.get(idx);
                            long gap = n1.time - n0.time;
                            double score = (gap / dur)
                                    * (0.70 + 0.60 * (c.velocity / 100.0))
                                    * (c.isSustain ? 0.35 : 1.0);
                            if (score < bestScore) {
                                bestScore = score;
                                victimNoteId = id;
                                victimPos = pickPos;
                                victimIdx = idx;
                            }
                        }
                    }
                } else {
                    // Every ringing note is distinct: protect melody, bass, drum accents, and rare voices
                    int minPitch = Integer.MAX_VALUE;
                    int maxPitch = Integer.MIN_VALUE;
                    for (int p = 0; p < presentCount; p++) {
                        int id = presentIds[p];
                        if (IS_MELODIC_CACHE[id]) {
                            int mp = MIDI_PITCH_CACHE[id];
                            if (mp < minPitch) minPitch = mp;
                            if (mp > maxPitch) maxPitch = mp;
                        }
                    }
                    int lowestKeepScore = Integer.MAX_VALUE;
                    for (int p = 0; p < presentCount; p++) {
                        int id = presentIds[p];
                        int idx = byNote[id][0];
                        Note c = notes.get(idx);
                        int keepScore = c.velocity * 10;
                        if (c.isSustain) keepScore -= 1000;
                        int inst = id / 25;
                        if (IS_MELODIC_CACHE[id]) {
                            int mp = MIDI_PITCH_CACHE[id];
                            if (mp == maxPitch || mp == minPitch) keepScore += 150;
                        } else if ((inst == 1 || inst == 2) && c.velocity >= 60) {
                            keepScore += 100;
                        }
                        if (c.time - lastEndedOrPlayed[id] < DURATION_CACHE[id] * 3L / 2L) {
                            keepScore -= 80;
                        }
                        if (keepScore < lowestKeepScore) {
                            lowestKeepScore = keepScore;
                            victimNoteId = id;
                            victimPos = 0;
                            victimIdx = idx;
                        }
                    }
                }

                if (victimIdx >= 0) {
                    evicted[victimIdx] = true;
                    dropped[victimIdx] = true;
                    droppedCount++;
                    // Drop any < MERGE_WINDOW companions riding on the evicted note so peak <= max always holds
                    for (int ch = firstChild[victimIdx]; ch != -1; ch = nextSibling[ch]) {
                        if (!dropped[ch]) {
                            dropped[ch] = true;
                            droppedCount++;
                        }
                    }
                    removeAtByNote(byNote, byNoteSize, victimNoteId, victimPos);
                    activeCount--;
                    if (byNoteSize[victimNoteId] == 0) {
                        removePresent(presentIds, posInPresent, victimNoteId, --presentCount);
                    }
                }
            }
        }

        if (droppedCount > 0) {
            ArrayList<Note> kept = new ArrayList<>(n - droppedCount);
            Arrays.fill(song.requiredNotes, false);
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
    public static int peak(List<Note> notes, int threshold) {
        int n = notes.size();
        if (n == 0) return 0;
        long[] heapEnd = new long[Math.min(Math.max(64, n), 1024)];
        int heapSize = 0;
        long[] lastCounted = new long[500];
        Arrays.fill(lastCounted, Long.MIN_VALUE / 2);
        int best = 0;
        for (int i = 0; i < n; i++) {
            Note note = notes.get(i);
            if (note.velocity < threshold) continue;
            int id = note.noteId;
            if (id < 0 || id >= 500) continue;
            long now = note.time;
            if (now - lastCounted[id] < MERGE_WINDOW) continue;
            lastCounted[id] = now;
            while (heapSize > 0 && heapEnd[0] <= now) {
                heapSize--;
                if (heapSize > 0) {
                    heapEnd[0] = heapEnd[heapSize];
                    siftDownLong(heapEnd, heapSize, 0);
                }
            }
            if (heapSize == heapEnd.length) {
                heapEnd = Arrays.copyOf(heapEnd, heapEnd.length * 2);
            }
            heapEnd[heapSize] = now + DURATION_CACHE[id];
            siftUpLong(heapEnd, heapSize++);
            if (heapSize > best) best = heapSize;
        }
        return best;
    }

    private static void removeFromByNote(int[][] byNote, int[] byNoteSize, int noteId, int targetIdx) {
        int[] arr = byNote[noteId];
        int sz = byNoteSize[noteId];
        for (int k = 0; k < sz; k++) {
            if (arr[k] == targetIdx) {
                removeAtByNote(byNote, byNoteSize, noteId, k);
                return;
            }
        }
    }

    private static void removeAtByNote(int[][] byNote, int[] byNoteSize, int noteId, int pos) {
        int[] arr = byNote[noteId];
        int sz = byNoteSize[noteId] - 1;
        if (pos < sz) {
            System.arraycopy(arr, pos + 1, arr, pos, sz - pos);
        }
        byNoteSize[noteId] = sz;
    }

    private static void removePresent(int[] presentIds, int[] posInPresent, int noteId, int lastIdx) {
        int pos = posInPresent[noteId];
        if (pos != lastIdx) {
            int moved = presentIds[lastIdx];
            presentIds[pos] = moved;
            posInPresent[moved] = pos;
        }
        posInPresent[noteId] = -1;
    }

    private static void siftUp(int[] idx, long[] end, int pos) {
        int i = idx[pos];
        long e = end[pos];
        while (pos > 0) {
            int parent = (pos - 1) >>> 1;
            if (end[parent] <= e) break;
            idx[pos] = idx[parent];
            end[pos] = end[parent];
            pos = parent;
        }
        idx[pos] = i;
        end[pos] = e;
    }

    private static void siftDown(int[] idx, long[] end, int size, int pos) {
        int i = idx[pos];
        long e = end[pos];
        int half = size >>> 1;
        while (pos < half) {
            int child = (pos << 1) + 1;
            int right = child + 1;
            if (right < size && end[right] < end[child]) child = right;
            if (e <= end[child]) break;
            idx[pos] = idx[child];
            end[pos] = end[child];
            pos = child;
        }
        idx[pos] = i;
        end[pos] = e;
    }

    private static void siftUpLong(long[] end, int pos) {
        long e = end[pos];
        while (pos > 0) {
            int parent = (pos - 1) >>> 1;
            if (end[parent] <= e) break;
            end[pos] = end[parent];
            pos = parent;
        }
        end[pos] = e;
    }

    private static void siftDownLong(long[] end, int size, int pos) {
        long e = end[pos];
        int half = size >>> 1;
        while (pos < half) {
            int child = (pos << 1) + 1;
            int right = child + 1;
            if (right < size && end[right] < end[child]) child = right;
            if (e <= end[child]) break;
            end[pos] = end[child];
            pos = child;
        }
        end[pos] = e;
    }
}
