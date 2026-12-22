package com.github.hhhzzzsss.songplayer.song;

import com.github.hhhzzzsss.songplayer.SongPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Finds a song in the songs folder from an approximate name: ignores case, accents, punctuation and word order,
 * accepts partial words, and tolerates small typos.
 */
public class SongSearch {
    private static final String[] EXTENSIONS = {".mid", ".midi", ".nbs", ".txt"};
    private static final long CACHE_TTL_MS = 5000L;
    private static Path cachedDir = null;
    private static long cachedAt = 0L;
    private static List<IndexedSong> cachedEntries = List.of();

    private record IndexedSong(Path path, String relativeName, String normBase, String normRelNoExt) {}

    private static synchronized List<IndexedSong> scanSongs(Path songDir) {
        long now = System.currentTimeMillis();
        if (songDir.equals(cachedDir) && now - cachedAt < CACHE_TTL_MS) {
            return cachedEntries;
        }
        List<IndexedSong> all = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(songDir, 8)) {
            for (Path p : (Iterable<Path>) walk::iterator) {
                if (!Files.isRegularFile(p)) continue;
                String fileName = p.getFileName().toString();
                String lower = fileName.toLowerCase(Locale.ROOT);
                String ext = null;
                for (String e : EXTENSIONS) if (lower.endsWith(e)) { ext = e; break; }
                if (ext == null) continue;
                String relative = songDir.relativize(p).toString().replace('\\', '/');
                String baseName = fileName.substring(0, fileName.length() - ext.length());
                String normBase = normalize(baseName);
                String normRel = normalize(relative.substring(0, relative.length() - ext.length()));
                all.add(new IndexedSong(p, relative, normBase, normRel));
            }
        } catch (IOException e) {
            return List.of();
        }
        // Keep the copy closest to the root when duplicates exist across folders
        all.sort(Comparator.<IndexedSong>comparingInt(c -> c.relativeName.split("/").length).thenComparing(c -> c.relativeName.length()));
        java.util.Set<String> seen = new java.util.HashSet<>();
        List<IndexedSong> unique = new ArrayList<>();
        for (IndexedSong c : all) {
            if (seen.add(c.normBase)) unique.add(c);
        }
        unique.sort(Comparator.comparing(c -> c.normRelNoExt));
        cachedDir = songDir;
        cachedAt = now;
        cachedEntries = unique;
        return unique;
    }

    public static class Candidate {
        public final Path path;
        public final String relativeName; // path inside the songs folder, with "/" separators
        public final int score;
        Candidate(Path path, String relativeName, int score) {
            this.path = path;
            this.relativeName = relativeName;
            this.score = score;
        }
    }

    public static class Result {
        public final Candidate match;          // set when there is a clear best match
        public final List<Candidate> suggestions; // otherwise, the best few candidates
        Result(Candidate match, List<Candidate> suggestions) {
            this.match = match;
            this.suggestions = suggestions;
        }
    }

    public static Result find(String query) {
        return find(SongPlayer.SONG_DIR, query);
    }

    public static Result find(Path songDir, String query) {
        List<Candidate> all = search(songDir, query, Integer.MAX_VALUE);
        if (all.isEmpty()) return new Result(null, List.of());
        Candidate best = all.get(0);
        // A clear winner: it is alone, or noticeably better than the second
        if (all.size() == 1 || best.score - all.get(1).score >= 60 || best.score >= 1000) {
            return new Result(best, List.of());
        }
        return new Result(null, all.subList(0, Math.min(8, all.size())));
    }

    public static List<Candidate> search(String query, int limit) {
        return search(SongPlayer.SONG_DIR, query, limit);
    }

    /** Every song in the songs folder (one entry per song), sorted by name. */
    public static List<Candidate> listAll() {
        return listAll(SongPlayer.SONG_DIR);
    }

    public static List<Candidate> listAll(Path songDir) {
        List<IndexedSong> entries = scanSongs(songDir);
        List<Candidate> result = new ArrayList<>(entries.size());
        for (IndexedSong e : entries) {
            result.add(new Candidate(e.path(), e.relativeName(), 0));
        }
        return result;
    }

    /** Every song matching the query, best first (one entry per song even if it exists in several folders). */
    public static List<Candidate> search(Path songDir, String query, int limit) {
        String normQuery = normalize(query);
        if (normQuery.isEmpty()) return List.of();
        String[] tokens = normQuery.split(" ");

        List<IndexedSong> entries = scanSongs(songDir);
        List<Candidate> matches = new ArrayList<>();
        for (IndexedSong e : entries) {
            int s = score(normQuery, tokens, e.normBase(), e.normRelNoExt());
            if (s > 0) matches.add(new Candidate(e.path(), e.relativeName(), s));
        }
        matches.sort(Comparator.<Candidate>comparingInt(c -> -c.score).thenComparing(c -> c.relativeName.length()));
        return matches.size() > limit ? new ArrayList<>(matches.subList(0, limit)) : matches;
    }

    private static int score(String normQuery, String[] tokens, String name, String path) {
        if (name.equals(normQuery) || path.equals(normQuery)) return 1000;

        // Every word of the query is contained in the name: a very good match
        boolean allContained = true;
        for (String t : tokens) if (!name.contains(t) && !path.contains(t)) { allContained = false; break; }
        if (allContained) {
            int score = 500;
            if (name.startsWith(normQuery)) score += 100;
            else if (name.contains(normQuery)) score += 60;
            score += Math.max(0, 100 - Math.abs(name.length() - normQuery.length()));
            return score;
        }

        // Otherwise match each word of the query against the words of the name, with a small tolerance for typos
        String[] words = name.split(" ");
        double total = 0;
        for (String t : tokens) {
            double best = 0;
            for (String w : words) {
                double s = 0;
                if (w.equals(t)) s = 3;
                else if (t.length() >= 3 && w.startsWith(t)) s = 2;
                else if (t.length() >= 3 && w.contains(t)) s = 1.5;
                else {
                    int maxDist = t.length() >= 8 ? 2 : t.length() >= 4 ? 1 : 0;
                    if (maxDist > 0 && editDistance(t, w, maxDist) <= maxDist) s = 1;
                    else if (maxDist > 0 && w.length() > t.length() && editDistance(t, w.substring(0, t.length()), maxDist) <= maxDist) s = 0.8;
                }
                best = Math.max(best, s);
            }
            if (best == 0) return 0; // a word of the query matches nothing
            total += best;
        }
        return (int) (100 * total / tokens.length);
    }

    /** Levenshtein distance, giving up early (returning max+1) once it can't be within max. */
    static int editDistance(String a, String b, int max) {
        if (Math.abs(a.length() - b.length()) > max) return max + 1;
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            int rowMin = cur[0];
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                rowMin = Math.min(rowMin, cur[j]);
            }
            if (rowMin > max) return max + 1;
            int[] tmp = prev; prev = cur; cur = tmp;
        }
        return prev[b.length()];
    }

    public static String normalize(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        n = n.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        return n;
    }
}
