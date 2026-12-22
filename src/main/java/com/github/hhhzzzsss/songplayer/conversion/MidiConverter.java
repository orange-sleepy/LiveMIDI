package com.github.hhhzzzsss.songplayer.conversion;

import com.github.hhhzzzsss.songplayer.song.DownloadUtils;
import com.github.hhhzzzsss.songplayer.song.Instrument;
import com.github.hhhzzzsss.songplayer.song.Note;
import com.github.hhhzzzsss.songplayer.song.Song;

import javax.sound.midi.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;

public class MidiConverter {
	public static final int SET_INSTRUMENT = 0xC0;
	public static final int SET_TEMPO = 0x51;
	public static final int NOTE_ON = 0x90;
	public static final int NOTE_OFF = 0x80;
	public static final int CONTROL_CHANGE = 0xB0;
	public static final int PITCH_BEND = 0xE0;
	private static final long MAX_SUSTAIN_MS = 15_000L;
	private static final long UNISON_DEDUP_MS = 5L;

	public static Song getSongFromUrl(URL url) throws IOException, InvalidMidiDataException, URISyntaxException, NoSuchAlgorithmException, KeyManagementException {
		Sequence sequence = MidiSystem.getSequence(DownloadUtils.DownloadToInputStream(url, 5*1024*1024));
		return getSong(sequence, Paths.get(url.toURI().getPath()).getFileName().toString());
	}

	public static Song getSongFromFile(Path file) throws InvalidMidiDataException, IOException {
		Sequence sequence = MidiSystem.getSequence(file.toFile());
		return getSong(sequence, file.getFileName().toString());
	}

	public static Song getSongFromBytes(byte[] bytes, String name) throws InvalidMidiDataException, IOException {
		Sequence sequence;
		try {
			sequence = MidiSystem.getSequence(new ByteArrayInputStream(bytes));
		}
		catch (InvalidMidiDataException | IOException e) {
			// Some midis contain invalid system messages that Java refuses; retry with a cleaned-up copy
			sequence = MidiSystem.getSequence(new ByteArrayInputStream(MidiSanitizer.sanitize(bytes)));
		}
		return getSong(sequence, name);
	}
    
	public static Song getSong(Sequence sequence, String name) {
		Song song = new Song(name);
		com.github.hhhzzzsss.songplayer.song.RenderSettings.Stats stats = new com.github.hhhzzzsss.songplayer.song.RenderSettings.Stats();
		boolean sustain = com.github.hhhzzzsss.songplayer.song.RenderSettings.sustain();
		int sustainInterval = com.github.hhhzzzsss.songplayer.song.RenderSettings.sustainInterval();
		boolean octaveFolding = com.github.hhhzzzsss.songplayer.song.RenderSettings.octaveFolding();
		boolean extendedDrums = com.github.hhhzzzsss.songplayer.song.RenderSettings.extendedDrums();
		int transpose = com.github.hhhzzzsss.songplayer.song.RenderSettings.transpose;
		boolean copper = com.github.hhhzzzsss.songplayer.playing.CopperSupport.isSupported();
		boolean[] mutedChannels = new boolean[16];
		Instrument[] forcedInstruments = new Instrument[16];
		for (int ch = 0; ch < 16; ch++) {
			mutedChannels[ch] = com.github.hhhzzzsss.songplayer.song.RenderSettings.channelMuted(ch);
			forcedInstruments[ch] = com.github.hhhzzzsss.songplayer.song.RenderSettings.channelInstrument(ch);
		}

		float divType = sequence.getDivisionType();
		double tpq = Math.max(1, sequence.getResolution());
		boolean isPpq = divType == Sequence.PPQ;
		double smpteMicrosPerTick = isPpq ? 0.0 : 1_000_000.0 / (divType * tpq);

		ArrayList<MidiEvent> tempoEvents = new ArrayList<>();
		if (isPpq) {
			for (Track track : sequence.getTracks()) {
				for (int i = 0; i < track.size(); i++) {
					MidiEvent event = track.get(i);
					MidiMessage message = event.getMessage();
					if (message instanceof MetaMessage mm && mm.getType() == SET_TEMPO) {
						tempoEvents.add(event);
					}
				}
			}
			tempoEvents.sort((a, b) -> Long.compare(a.getTick(), b.getTick()));
		}

		for (Track track : sequence.getTracks()) {
			double microTime = 0.0;
			int[] instrumentIds = new int[16];
			int[] channelVolume = new int[16];
			int[] channelExpression = new int[16];
			boolean[] pedalDown = new boolean[16];
			int[] pitchBendSemis = new int[16];
			double[] bendRange = new double[16];
			int[] rpnMsb = new int[16];
			int[] rpnLsb = new int[16];
			java.util.Arrays.fill(channelVolume, 127);
			java.util.Arrays.fill(channelExpression, 127);
			java.util.Arrays.fill(bendRange, 2.0);
			java.util.Arrays.fill(rpnMsb, 127);
			java.util.Arrays.fill(rpnLsb, 127);

			// Notes being held: channel*128+pitch -> {startMicros, noteId, velocity, releasedToPedal (0 or 1)}
			HashMap<Integer, long[]> held = new HashMap<>();
			int mpq = 500000;
			int tempoEventIdx = 0;
			long prevTick = 0;

			for (int i = 0; i < track.size(); i++) {
				MidiEvent event = track.get(i);
				MidiMessage message = event.getMessage();
				long tick = event.getTick();

				if (isPpq) {
					while (tempoEventIdx < tempoEvents.size() && tick >= tempoEvents.get(tempoEventIdx).getTick()) {
						long tempoTick = tempoEvents.get(tempoEventIdx).getTick();
						long deltaTick = tempoTick - prevTick;
						if (deltaTick > 0) {
							microTime += ((double) mpq / tpq) * deltaTick;
							prevTick = tempoTick;
						}
						MetaMessage mm = (MetaMessage) tempoEvents.get(tempoEventIdx).getMessage();
						byte[] data = mm.getData();
						if (data.length >= 3) {
							int newMpq = (data[2] & 0xFF) | ((data[1] & 0xFF) << 8) | ((data[0] & 0xFF) << 16);
							if (newMpq != 0) mpq = newMpq;
						}
						tempoEventIdx++;
					}
				}

				if (message instanceof ShortMessage sm) {
					int cmd = sm.getCommand();
					int channel = sm.getChannel();

					if (cmd == SET_INSTRUMENT) {
						instrumentIds[channel] = sm.getData1();
					}
					else if (cmd == CONTROL_CHANGE) {
						int cc = sm.getData1();
						int val = sm.getData2();
						if (cc == 7) {
							channelVolume[channel] = val;
						} else if (cc == 11) {
							channelExpression[channel] = val;
						} else if (cc == 64) {
							// Sustain pedal
							boolean down = val >= 64;
							if (pedalDown[channel] && !down) {
								long deltaTick = tick - prevTick;
								if (deltaTick > 0) {
									microTime += isPpq ? ((double) mpq / tpq) * deltaTick : smpteMicrosPerTick * deltaTick;
									prevTick = tick;
								}
								long nowMs = Math.round(microTime / 1000.0);
								var it = held.entrySet().iterator();
								while (it.hasNext()) {
									var entry = it.next();
									if ((entry.getKey() >> 7) == channel && entry.getValue()[3] == 1) {
										emitSustainRepeats(song, stats, sustain, sustainInterval, entry.getValue(), nowMs);
										it.remove();
									}
								}
								if (nowMs > song.length) song.length = nowMs;
							}
							pedalDown[channel] = down;
						} else if (cc == 100) {
							rpnLsb[channel] = val;
						} else if (cc == 101) {
							rpnMsb[channel] = val;
						} else if (cc == 6 && rpnMsb[channel] == 0 && rpnLsb[channel] == 0) {
							// RPN 0,0: Pitch Bend Sensitivity (MSB in semitones)
							if (val > 0 && val <= 24) bendRange[channel] = val;
						} else if (cc == 120 || cc == 123) {
							// All Sound Off / All Notes Off
							long deltaTick = tick - prevTick;
							if (deltaTick > 0) {
								microTime += isPpq ? ((double) mpq / tpq) * deltaTick : smpteMicrosPerTick * deltaTick;
								prevTick = tick;
							}
							long nowMs = Math.round(microTime / 1000.0);
							var it = held.entrySet().iterator();
							while (it.hasNext()) {
								var entry = it.next();
								if ((entry.getKey() >> 7) == channel) {
									emitSustainRepeats(song, stats, sustain, sustainInterval, entry.getValue(), nowMs);
									it.remove();
								}
							}
						}
					}
					else if (cmd == PITCH_BEND) {
						int bend14 = (sm.getData1() & 0x7F) | ((sm.getData2() & 0x7F) << 7);
						pitchBendSemis[channel] = (int) Math.round(((bend14 - 8192) / 8192.0) * bendRange[channel]);
					}
					else if (cmd == NOTE_ON && sm.getData2() > 0) {
						int pitch = sm.getData1();
						long deltaTick = tick - prevTick;
						if (deltaTick > 0) {
							microTime += isPpq ? ((double) mpq / tpq) * deltaTick : smpteMicrosPerTick * deltaTick;
							prevTick = tick;
						}
						long microRounded = Math.round(microTime);
						long timeMs = microRounded / 1000L;

						// Respect MIDI channel volume (CC 7) and expression (CC 11)
						if (channelVolume[channel] == 0 || channelExpression[channel] == 0) {
							stats.muted++;
							continue;
						}
						double volScale = (channelVolume[channel] / 127.0) * (channelExpression[channel] / 127.0);
						int velocity = Math.max(1, (int) Math.round((sm.getData2() * 100.0 / 127.0) * volScale));

						// If this pitch was already held, close out its previous hold before starting the new attack
						if (channel != 9) {
							long[] prevHeld = held.remove(channel * 128 + pitch);
							if (prevHeld != null) {
								emitSustainRepeats(song, stats, sustain, sustainInterval, prevHeld, timeMs);
							}
						}

						Note note = null;
						if (mutedChannels[channel]) {
							stats.muted++;
						}
						else if (forcedInstruments[channel] != null) {
							Instrument forced = forcedInstruments[channel];
							int bentPitch = channel == 9 ? pitch : pitch + transpose + pitchBendSemis[channel];
							int p = bentPitch - forced.offset;
							int folded = com.github.hhhzzzsss.songplayer.song.RenderSettings.foldIntoRange(p);
							if (folded != p) stats.folded++;
							note = new Note(folded + forced.instrumentId * 25, timeMs, velocity);
						}
						else if (channel == 9) {
							note = getMidiPercussionNote(pitch, velocity, microRounded, extendedDrums);
							if (note != null && !isStandardDrum(pitch)) stats.extraDrums++;
						}
						else {
							int p = Math.max(0, Math.min(127, pitch + transpose + pitchBendSemis[channel]));
							note = getMidiInstrumentNoteExact(instrumentIds[channel], p, velocity, microRounded, copper);
							if (note == null && octaveFolding) {
								note = getMidiInstrumentNoteFolded(instrumentIds[channel], p, velocity, microRounded, copper);
								if (note != null) stats.folded++;
							}
						}
						if (note != null) {
							song.add(note);
							if (channel != 9 && sustain) {
								held.put(channel * 128 + pitch, new long[]{microRounded, note.noteId, velocity, 0});
							}
						}
						else if (!mutedChannels[channel]) {
							stats.lost++;
						}

						if (timeMs > song.length) {
							song.length = timeMs;
						}
					}
					else if (cmd == NOTE_OFF || cmd == NOTE_ON) { // note on with velocity 0 is a note off
						long deltaTick = tick - prevTick;
						if (deltaTick > 0) {
							microTime += isPpq ? ((double) mpq / tpq) * deltaTick : smpteMicrosPerTick * deltaTick;
							prevTick = tick;
						}
						long timeMs = Math.round(microTime / 1000.0);
						int key = channel * 128 + sm.getData1();
						if (pedalDown[channel]) {
							long[] h = held.get(key);
							if (h != null) h[3] = 1; // kept alive by sustain pedal
						} else {
							long[] h = held.remove(key);
							if (h != null) {
								emitSustainRepeats(song, stats, sustain, sustainInterval, h, timeMs);
							}
						}
						if (timeMs > song.length) {
							song.length = timeMs;
						}
					}
				}
			}
		}

		song.sort();
		deduplicateUnison(song);
		com.github.hhhzzzsss.songplayer.song.RenderSettings.lastStats = stats;
		song.renderStats = stats;

		// Shift to beginning if leading silence is too long
		if (!song.notes.isEmpty()) {
			long firstTime = song.notes.get(0).time;
			if (firstTime > 1000) {
				long shift = firstTime - 1000;
				for (Note note : song.notes) {
					note.time -= shift;
				}
				song.length = Math.max(0L, song.length - shift);
			}
			long lastNoteTime = song.notes.get(song.notes.size() - 1).time;
			if (song.length < lastNoteTime + 500) {
				song.length = lastNoteTime + 500;
			}
		}

		return song;
	}

	private static void emitSustainRepeats(Song song, com.github.hhhzzzsss.songplayer.song.RenderSettings.Stats stats,
	                                       boolean sustain, int sustainInterval, long[] h, long endMs) {
		if (!sustain || h == null) return;
		int noteId = (int) h[1];
		long natural = com.github.hhhzzzsss.songplayer.song.NoteLimiter.durationOf(noteId);
		long interval = sustainInterval > 0 ? Math.max(50, sustainInterval) : Math.max(50, natural * 9 / 10);
		long start = h[0] / 1000L;
		long cappedEnd = Math.min(endMs, start + MAX_SUSTAIN_MS);
		if (cappedEnd - start > natural) {
			for (long t = start + interval; t < cappedEnd - 30; t += interval) {
				song.add(new Note(noteId, t, (int) h[2], true));
				stats.sustain++;
			}
		}
	}

	/** Merges exact unison hits on the same noteblock within a few ms (e.g. doubled tracks), keeping the louder real attack. */
	private static void deduplicateUnison(Song song) {
		ArrayList<Note> notes = song.notes;
		int n = notes.size();
		if (n <= 1) return;
		long[] lastTime = new long[500];
		int[] lastKeptIdx = new int[500];
		java.util.Arrays.fill(lastTime, Long.MIN_VALUE / 2);
		java.util.Arrays.fill(lastKeptIdx, -1);
		ArrayList<Note> deduped = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			Note cur = notes.get(i);
			int id = cur.noteId;
			if (id >= 0 && id < 500 && cur.time - lastTime[id] <= UNISON_DEDUP_MS && lastKeptIdx[id] >= 0) {
				Note prev = deduped.get(lastKeptIdx[id]);
				if (!cur.isSustain && prev.isSustain) {
					prev.isSustain = false;
				}
				if (cur.velocity > prev.velocity) {
					prev.velocity = cur.velocity;
				}
				continue;
			}
			if (id >= 0 && id < 500) {
				lastTime[id] = cur.time;
				lastKeptIdx[id] = deduped.size();
			}
			deduped.add(cur);
		}
		if (deduped.size() < n) {
			song.notes = deduped;
		}
	}

	public static Note getMidiInstrumentNote(int midiInstrument, int midiPitch, int velocity, long microTime) {
		return getMidiInstrumentNote(midiInstrument, midiPitch, velocity, microTime, com.github.hhhzzzsss.songplayer.song.RenderSettings.octaveFolding());
	}

	/** @param fold when the pitch is out of the range of every instrument, move it by octaves until one can play it */
	public static Note getMidiInstrumentNote(int midiInstrument, int midiPitch, int velocity, long microTime, boolean fold) {
		boolean copper = com.github.hhhzzzsss.songplayer.playing.CopperSupport.isSupported();
		Note note = getMidiInstrumentNoteExact(midiInstrument, midiPitch, velocity, microTime, copper);
		if (note != null || !fold) return note;
		return getMidiInstrumentNoteFolded(midiInstrument, midiPitch, velocity, microTime, copper);
	}

	private static Note getMidiInstrumentNoteFolded(int midiInstrument, int midiPitch, int velocity, long microTime, boolean copper) {
		// An instrument that has no noteblock equivalent (sound effects mostly): play it as a piano
		if (!instrumentMap.containsKey(midiInstrument)) midiInstrument = 0;
		Note note;
		for (int octaves = 1; octaves <= 6; octaves++) {
			int up = midiPitch + 12 * octaves;
			int down = midiPitch - 12 * octaves;
			if (midiPitch < 64) { // low notes go up first
				if (up <= 127 && (note = getMidiInstrumentNoteExact(midiInstrument, up, velocity, microTime, copper)) != null) return note;
				if (down >= 0 && (note = getMidiInstrumentNoteExact(midiInstrument, down, velocity, microTime, copper)) != null) return note;
			} else {
				if (down >= 0 && (note = getMidiInstrumentNoteExact(midiInstrument, down, velocity, microTime, copper)) != null) return note;
				if (up <= 127 && (note = getMidiInstrumentNoteExact(midiInstrument, up, velocity, microTime, copper)) != null) return note;
			}
		}
		return null;
	}

	private static Note getMidiInstrumentNoteExact(int midiInstrument, int midiPitch, int velocity, long microTime, boolean copper) {
		if (midiPitch < 0 || midiPitch > 127) return null;
		Instrument instrument = null;
		Instrument[] instrumentList = instrumentMap.get(midiInstrument);
		if (instrumentList != null) {
			for (Instrument candidateInstrument : instrumentList) {
				if (!copper && candidateInstrument.instrumentId >= 16) continue;
				if (midiPitch >= candidateInstrument.offset && midiPitch <= candidateInstrument.offset + 24) {
					instrument = candidateInstrument;
					break;
				}
			}
		}

		if (instrument == null) {
			return null;
		}

		int pitch = midiPitch - instrument.offset;
		int noteId = pitch + instrument.instrumentId * 25;
		long time = microTime / 1000L;

		return new Note(noteId, time, velocity);
	}

	public static boolean isStandardDrum(int midiPitch) {
		return percussionMap.containsKey(midiPitch);
	}

	public static Note getMidiPercussionNote(int midiPitch, int velocity, long microTime) {
		return getMidiPercussionNote(midiPitch, velocity, microTime, com.github.hhhzzzsss.songplayer.song.RenderSettings.extendedDrums());
	}

	private static Note getMidiPercussionNote(int midiPitch, int velocity, long microTime, boolean extendedDrums) {
		if (!percussionMap.containsKey(midiPitch) && extendedDrums) {
			Integer noteId = extendedPercussion(midiPitch);
			if (noteId != null) return new Note(noteId, microTime / 1000L, velocity);
		}
		return getMidiPercussionNoteStandard(midiPitch, velocity, microTime);
	}

	/**
	 * Drum sounds outside General MIDI's 35-87: the GS/XG extras (27-34 and 88+) and the low notes that some
	 * programs export kicks on (24 for example).
	 */
	private static Integer extendedPercussion(int midiPitch) {
		com.github.hhhzzzsss.songplayer.song.Instrument bd = com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM;
		com.github.hhhzzzsss.songplayer.song.Instrument sn = com.github.hhhzzzsss.songplayer.song.Instrument.SNARE;
		com.github.hhhzzzsss.songplayer.song.Instrument hat = com.github.hhhzzzsss.songplayer.song.Instrument.HAT;
		com.github.hhhzzzsss.songplayer.song.Instrument bell = com.github.hhhzzzsss.songplayer.song.Instrument.BELL;
		switch (midiPitch) {
			case 25: return 6 + 25 * sn.instrumentId;   // snare roll
			case 26: return 14 + 25 * hat.instrumentId; // finger snap
			case 27: return 20 + 25 * hat.instrumentId; // high Q
			case 28: return 10 + 25 * sn.instrumentId;  // slap
			case 29: return 4 + 25 * sn.instrumentId;   // scratch push
			case 30: return 2 + 25 * sn.instrumentId;   // scratch pull
			case 31: return 16 + 25 * hat.instrumentId; // sticks
			case 32: return 22 + 25 * hat.instrumentId; // square click
			case 33: return 12 + 25 * hat.instrumentId; // metronome click
			case 34: return 12 + 25 * bell.instrumentId; // metronome bell
		}
		if (midiPitch < 25) {
			// Kicks: lower note, lower kick
			return Math.max(0, Math.min(24, midiPitch / 2 + 2)) + 25 * bd.instrumentId;
		}
		if (midiPitch > 87) {
			// High percussion and effects: hats and snares, alternating so they stay distinct
			int i = midiPitch - 88;
			return (i % 2 == 0 ? hat : sn).instrumentId * 25 + Math.min(24, 8 + i / 2);
		}
		return null;
	}

	private static Note getMidiPercussionNoteStandard(int midiPitch, int velocity, long microTime) {
		if (percussionMap.containsKey(midiPitch)) {
			int noteId = percussionMap.get(midiPitch);
			long time = microTime / 1000L;

			return new Note(noteId, time, velocity);
		}
		return null;
	}

	public static HashMap<Integer, com.github.hhhzzzsss.songplayer.song.Instrument[]> instrumentMap = new HashMap<>();
	static {
		// Piano (HARP BASS BELL)
		instrumentMap.put(0, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Acoustic Grand Piano
		instrumentMap.put(1, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Bright Acoustic Piano
		instrumentMap.put(2, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Electric Grand Piano
		instrumentMap.put(3, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Honky-tonk Piano
		instrumentMap.put(4, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Electric Piano 1
		instrumentMap.put(5, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Electric Piano 2
		instrumentMap.put(6, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Harpsichord
		instrumentMap.put(7, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Clavinet

		// Chromatic Percussion (IRON_XYLOPHONE XYLOPHONE BASS)
		instrumentMap.put(8, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Celesta
		instrumentMap.put(9, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Glockenspiel
		instrumentMap.put(10, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Music Box
		instrumentMap.put(11, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Vibraphone
		instrumentMap.put(12, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Marimba
		instrumentMap.put(13, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Xylophone
		instrumentMap.put(14, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Tubular Bells
		instrumentMap.put(15, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Dulcimer

		// Organ (BIT DIDGERIDOO BELL)
		instrumentMap.put(16, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Drawbar Organ
		instrumentMap.put(17, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Percussive Organ
		instrumentMap.put(18, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Rock Organ
		instrumentMap.put(19, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Church Organ
		instrumentMap.put(20, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Reed Organ
		instrumentMap.put(21, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Accordian
		instrumentMap.put(22, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Harmonica
		instrumentMap.put(23, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Tango Accordian

		// Guitar (BIT DIDGERIDOO BELL)
		instrumentMap.put(24, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Acoustic Guitar (nylon)
		instrumentMap.put(25, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Acoustic Guitar (steel)
		instrumentMap.put(26, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Electric Guitar (jazz)
		instrumentMap.put(27, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Electric Guitar (clean)
		instrumentMap.put(28, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Electric Guitar (muted)
		instrumentMap.put(29, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Overdriven Guitar
		instrumentMap.put(30, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Distortion Guitar
		instrumentMap.put(31, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Guitar Harmonics

		// Bass
		instrumentMap.put(32, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Acoustic Bass
		instrumentMap.put(33, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Electric Bass (finger)
		instrumentMap.put(34, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Electric Bass (pick)
		instrumentMap.put(35, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Fretless Bass
		instrumentMap.put(36, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Slap Bass 1
		instrumentMap.put(37, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Slap Bass 2
		instrumentMap.put(38, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Synth Bass 1
		instrumentMap.put(39, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE}); // Synth Bass 2

		// Strings
		instrumentMap.put(40, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Violin
		instrumentMap.put(41, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Viola
		instrumentMap.put(42, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Cello
		instrumentMap.put(43, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.GUITAR, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Contrabass
		instrumentMap.put(44, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Tremolo Strings
		instrumentMap.put(45, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Pizzicato Strings
		instrumentMap.put(46, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.CHIME}); // Orchestral Harp
		instrumentMap.put(47, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Timpani

		// Ensenble
		instrumentMap.put(48, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // String Ensemble 1
		instrumentMap.put(49, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // String Ensemble 2
		instrumentMap.put(50, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Synth Strings 1
		instrumentMap.put(51, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Synth Strings 2
		instrumentMap.put(52, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Choir Aahs
		instrumentMap.put(53, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Voice Oohs
		instrumentMap.put(54, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Synth Choir
		instrumentMap.put(55, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Orchestra Hit

		// Brass
		instrumentMap.put(56, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_WEATHERED, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Trumpet
		instrumentMap.put(57, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_WEATHERED, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Trombone
		instrumentMap.put(58, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_OXIDIZED, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_WEATHERED, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Tuba
		instrumentMap.put(59, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_WEATHERED, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Muted Trumpet
		instrumentMap.put(60, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_WEATHERED, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // French Horn
		instrumentMap.put(61, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_WEATHERED, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Brass Section
		instrumentMap.put(62, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_EXPOSED, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_WEATHERED, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Synth Brass 1
		instrumentMap.put(63, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_EXPOSED, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET, com.github.hhhzzzsss.songplayer.song.Instrument.TRUMPET_WEATHERED, com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL}); // Synth Brass 2

		// Reed
		instrumentMap.put(64, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(65, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(66, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(67, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(68, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(69, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(70, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(71, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});

		// Pipe
		instrumentMap.put(72, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(73, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(74, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(75, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(76, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(77, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(78, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(79, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.FLUTE, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});

		// Synth Lead
		instrumentMap.put(80, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(81, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(82, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(83, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(84, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(85, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(86, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(87, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});

		// Synth Pad
		instrumentMap.put(88, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(89, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(90, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(91, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(92, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(93, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(94, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(95, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});

		// Synth Effects
//		instrumentMap.put(96, new Instrument[]{});
//		instrumentMap.put(97, new Instrument[]{});
		instrumentMap.put(98, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BIT, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(99, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(100, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(101, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(102, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(103, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});

		// Ethnic
		instrumentMap.put(104, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BANJO, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(105, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BANJO, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(106, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BANJO, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(107, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BANJO, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(108, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.BANJO, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(109, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(110, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});
		instrumentMap.put(111, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.HARP, com.github.hhhzzzsss.songplayer.song.Instrument.DIDGERIDOO, com.github.hhhzzzsss.songplayer.song.Instrument.BELL});

		// Percussive
		instrumentMap.put(112, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE});
		instrumentMap.put(113, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE});
		instrumentMap.put(114, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE});
		instrumentMap.put(115, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE});
		instrumentMap.put(116, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE});
		instrumentMap.put(117, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE});
		instrumentMap.put(118, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE});
		instrumentMap.put(119, new com.github.hhhzzzsss.songplayer.song.Instrument[]{com.github.hhhzzzsss.songplayer.song.Instrument.IRON_XYLOPHONE, com.github.hhhzzzsss.songplayer.song.Instrument.BASS, com.github.hhhzzzsss.songplayer.song.Instrument.XYLOPHONE});
	}

	public static HashMap<Integer, Integer> percussionMap = new HashMap<>();
	static {
		percussionMap.put(35, 10 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(36, 6  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(37, 6  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(38, 8  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(39, 6  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(40, 4  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(41, 6  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(42, 22 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(43, 13 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(44, 22 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(45, 15 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(46, 18 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(47, 20 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(48, 23 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(49, 17 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(50, 23 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(51, 24 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(52, 8  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(53, 13 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(54, 18 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(55, 18 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(56, 1  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(57, 13 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(58, 2  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(59, 13 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(60, 9  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(61, 2  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(62, 8  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(63, 22 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(64, 15 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(65, 13 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(66, 8  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(67, 8  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(68, 3  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(69, 20 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(70, 23 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(71, 24 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(72, 24 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(73, 17 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(74, 11 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(75, 18 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(76, 9  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(77, 5  + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(78, 22 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(79, 19 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(80, 17 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(81, 22 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(82, 22 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.SNARE.instrumentId);
		percussionMap.put(83, 24 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.CHIME.instrumentId);
		percussionMap.put(84, 24 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.CHIME.instrumentId);
		percussionMap.put(85, 21 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.HAT.instrumentId);
		percussionMap.put(86, 14 + 25* com.github.hhhzzzsss.songplayer.song.Instrument.BASEDRUM.instrumentId);
		percussionMap.put(87, 7  + 25* Instrument.BASEDRUM.instrumentId);
	}
}
