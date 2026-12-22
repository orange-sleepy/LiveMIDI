package com.github.hhhzzzsss.songplayer.song;

public class Note implements Comparable<Note> {
	public int noteId;
	public long time;
	public int velocity;
	public boolean isSustain;

	public Note(int note, long time) {
		this(note, time, 100, false);
	}

	public Note(int note, long time, int velocity) {
		this(note, time, velocity, false);
	}

	public Note(int note, long time, int velocity, boolean isSustain) {
		this.noteId = note;
		this.time = time;
		this.velocity = velocity;
		this.isSustain = isSustain;
	}

	@Override
	public int compareTo(Note other) {
		int cmp = Long.compare(this.time, other.time);
		if (cmp != 0) return cmp;
		cmp = Integer.compare(this.noteId, other.noteId);
		if (cmp != 0) return cmp;
		// Real attacks before sustain repeats, louder before quieter
		if (this.isSustain != other.isSustain) return this.isSustain ? 1 : -1;
		return Integer.compare(other.velocity, this.velocity);
	}
}
