package com.github.hhhzzzsss.songplayer.song;

import java.util.ArrayList;
import java.util.Collections;

public class Song {
	public ArrayList<Note> notes = new ArrayList<>();
	public String name;
	public int position = 0; // Current note index
	public boolean[] requiredNotes = new boolean[500];
	public boolean looping = false;
	public boolean paused = true;
	public long startTime = 0; // Start time in millis (kept for compatibility)
	private long startTimeNanos = 0; // Monotonic start time in nanoseconds
	public long length = 0; // Milliseconds in the song
	public long time = 0; // Time since start of song
	public long loopPosition = 0; // Milliseconds into the song to start looping
	public int loopCount = 0; // Number of times to loop
	public int currentLoop = 0; // Number of loops so far
	public int originalNoteCount = -1; // Notes before the simultaneous notes limit was applied (-1 if not applied yet)
	public int notesRemovedByLimiter = 0;
	public int peakBeforeLimiter = -1;
	public RenderSettings.Stats renderStats = null; // how the conversion went (MIDI only)
	public String sourceLocation = null; // url the song was downloaded from, to load it again with replay
	public java.nio.file.Path sourcePath = null; // file the song was loaded from, to load it again with replay

	public Song(String name) {
		this.name = name;
	}

	public Note get(int i) {
		return notes.get(i);
	}

	public void add(Note e) {
		notes.add(e);
		requiredNotes[e.noteId] = true;
	}

	public void sort() {
		Collections.sort(notes);
	}

	/**
	 * Starts playing song (does nothing if already playing)
	 */
	public void play() {
		if (paused) {
			paused = false;
			startTimeNanos = System.nanoTime() - time * 1_000_000L;
			startTime = System.currentTimeMillis() - time;
		}
	}

	/**
	 * Pauses song (does nothing if already paused)
	 */
	public void pause() {
		if (!paused) {
			// Recalculates time so that the song will continue playing after the exact point it was paused
			advanceTime();
			paused = true;
		}
	}

	public void reset() {
		paused = true;
		setTime(0);
		currentLoop = 0;
	}

	public void setTime(long t) {
		time = Math.max(0L, t);
		startTimeNanos = System.nanoTime() - time * 1_000_000L;
		startTime = System.currentTimeMillis() - time;
		position = findFirstNoteAtOrAfter(time);
	}

	public void advanceTime() {
		if (!paused) {
			time = (System.nanoTime() - startTimeNanos) / 1_000_000L;
		}
	}

	public boolean reachedNextNote() {
		if (position < notes.size()) {
			return notes.get(position).time <= time;
		} else {
			if (time > length && shouldLoop()) {
				loop();
				if (position < notes.size()) {
					return notes.get(position).time <= time;
				} else {
					return false;
				}
			} else {
				return false;
			}
		}
	}

	public Note getNextNote() {
		if (position >= notes.size()) {
			if (shouldLoop()) {
				loop();
			} else {
				return null;
			}
		}
		return notes.get(position++);
	}

	public boolean finished() {
		return time > length && !shouldLoop();
	}

	private void loop() {
		long span = Math.max(1L, length - loopPosition);
		startTimeNanos += span * 1_000_000L;
		startTime += span;
		time -= span;
		position = findFirstNoteAtOrAfter(loopPosition);
		currentLoop++;
	}

	private int findFirstNoteAtOrAfter(long targetTime) {
		int lo = 0;
		int hi = notes.size();
		while (lo < hi) {
			int mid = (lo + hi) >>> 1;
			if (notes.get(mid).time < targetTime) {
				lo = mid + 1;
			} else {
				hi = mid;
			}
		}
		return lo;
	}

	private boolean shouldLoop() {
		if (looping) {
			if (loopCount == 0) {
				return true;
			} else {
				return currentLoop < loopCount;
			}
		} else {
			return false;
		}
	}

	public int size() {
		return notes.size();
	}
}
