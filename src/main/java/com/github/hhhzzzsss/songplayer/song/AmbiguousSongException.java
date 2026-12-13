package com.github.hhhzzzsss.songplayer.song;

import java.io.IOException;
import java.util.List;

/** Thrown when an approximate song name matches several songs: the caller shows them so the user can pick one. */
public class AmbiguousSongException extends IOException {
    public final String query;
    public final List<SongSearch.Candidate> candidates;

    public AmbiguousSongException(String query, List<SongSearch.Candidate> candidates) {
        super("Several songs match \"" + query + "\"");
        this.query = query;
        this.candidates = candidates;
    }
}
