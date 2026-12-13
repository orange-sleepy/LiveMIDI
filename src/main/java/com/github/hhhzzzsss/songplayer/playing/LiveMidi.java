package com.github.hhhzzzsss.songplayer.playing;

import com.github.hhhzzzsss.songplayer.Util;
import com.github.hhhzzzsss.songplayer.conversion.MidiConverter;
import com.github.hhhzzzsss.songplayer.song.Note;
import com.github.hhhzzzsss.songplayer.song.Song;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Receiver;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Synthesizer;
import javax.sound.midi.Transmitter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Plays the notes of a real MIDI instrument (a USB keyboard, a synth...) live with the noteblocks.
 * The notes are received on Java's MIDI thread and played by SongHandler on the next frame.
 */
public final class LiveMidi {
    private static MidiDevice device;
    private static MidiDevice.Info currentInfo;
    private static Transmitter transmitter;
    // {noteId, time received in nanoseconds}
    private static final ConcurrentLinkedQueue<long[]> pendingNotes = new ConcurrentLinkedQueue<>();
    // Notes that couldn't be played quickly (stage being built, game paused...) are dropped instead of all playing at once later
    private static final long MAX_DELAY_NANOS = 250_000_000L;
    private static final int[] programs = new int[16];
    private static volatile int baseProgram = 0;
    private static volatile Song liveSong;
    // Live options (kept between sessions of live MIDI until the game is closed)
    public static volatile int transpose = 0;       // semitones added to what is played
    public static volatile int splitPoint = -1;     // MIDI note under which the low instrument plays, -1 = no split
    public static volatile int lowProgram = 32;     // instrument of the left hand when split (acoustic bass)
    public static volatile boolean sustain = false; // repeat held notes (and notes held by the sustain pedal)
    // Notes held down or by the pedal: key -> {noteId, last time played (ns), released (1/0)}
    private static final java.util.concurrent.ConcurrentHashMap<Integer, long[]> heldNotes = new java.util.concurrent.ConcurrentHashMap<>();
    private static final boolean[] pedalDown = new boolean[16];
    // Metronome: a click on a drum noteblock every beat, the first beat of each bar louder (another sound)
    public static volatile int metronomeBpm = 0;      // 0 = off
    public static volatile int metronomeBeatsPerBar = 4;
    private static long metronomeStart = 0;
    private static long metronomeBeat = -1;
    // Recording
    private static volatile java.util.List<long[]> recording = null; // {time ns, command, channel, data1, data2}
    private static long recordingStart;

    public static volatile int notesReceived = 0;
    public static volatile int notesMissing = 0;

    private LiveMidi() {}

    /** General MIDI instrument names, indexed by program number. */
    public static final String[] PROGRAM_NAMES = {
            "Acoustic Grand Piano", "Bright Acoustic Piano", "Electric Grand Piano", "Honky-tonk Piano", "Electric Piano 1", "Electric Piano 2",
            "Harpsichord", "Clavinet", "Celesta", "Glockenspiel", "Music Box", "Vibraphone",
            "Marimba", "Xylophone", "Tubular Bells", "Dulcimer", "Drawbar Organ", "Percussive Organ",
            "Rock Organ", "Church Organ", "Reed Organ", "Accordion", "Harmonica", "Tango Accordion",
            "Acoustic Guitar Nylon", "Acoustic Guitar Steel", "Electric Guitar Jazz", "Electric Guitar Clean", "Electric Guitar Muted", "Overdriven Guitar",
            "Distortion Guitar", "Guitar Harmonics", "Acoustic Bass", "Electric Bass Finger", "Electric Bass Pick", "Fretless Bass",
            "Slap Bass 1", "Slap Bass 2", "Synth Bass 1", "Synth Bass 2", "Violin", "Viola",
            "Cello", "Contrabass", "Tremolo Strings", "Pizzicato Strings", "Orchestral Harp", "Timpani",
            "String Ensemble 1", "String Ensemble 2", "Synth Strings 1", "Synth Strings 2", "Choir Aahs", "Voice Oohs",
            "Synth Choir", "Orchestra Hit", "Trumpet", "Trombone", "Tuba", "Muted Trumpet",
            "French Horn", "Brass Section", "Synth Brass 1", "Synth Brass 2", "Soprano Sax", "Alto Sax",
            "Tenor Sax", "Baritone Sax", "Oboe", "English Horn", "Bassoon", "Clarinet",
            "Piccolo", "Flute", "Recorder", "Pan Flute", "Blown Bottle", "Shakuhachi",
            "Whistle", "Ocarina", "Lead 1 Square", "Lead 2 Sawtooth", "Lead 3 Calliope", "Lead 4 Chiff",
            "Lead 5 Charang", "Lead 6 Voice", "Lead 7 Fifths", "Lead 8 Bass Lead", "Pad 1 New Age", "Pad 2 Warm",
            "Pad 3 Polysynth", "Pad 4 Choir", "Pad 5 Bowed", "Pad 6 Metallic", "Pad 7 Halo", "Pad 8 Sweep",
            "FX 1 Rain", "FX 2 Soundtrack", "FX 3 Crystal", "FX 4 Atmosphere", "FX 5 Brightness", "FX 6 Goblins",
            "FX 7 Echoes", "FX 8 Sci-fi", "Sitar", "Banjo", "Shamisen", "Koto",
            "Kalimba", "Bagpipe", "Fiddle", "Shanai", "Tinkle Bell", "Agogo",
            "Steel Drums", "Woodblock", "Taiko Drum", "Melodic Tom", "Synth Drum", "Reverse Cymbal",
            "Guitar Fret Noise", "Breath Noise", "Seashore", "Bird Tweet", "Telephone Ring", "Helicopter",
            "Applause", "Gunshot"
    };

    /** A name without spaces that can be typed in a command: "Acoustic Grand Piano" -> "acoustic_grand_piano". */
    public static String slug(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }

    /** A General MIDI program from its number (0-127) or its name (or the start of its name), or -1. */
    public static int parseProgram(String token) {
        String t = token.trim();
        try {
            int n = Integer.parseInt(t);
            return n >= 0 && n <= 127 ? n : -1;
        } catch (NumberFormatException ignored) {
        }
        String q = slug(t);
        if (q.isEmpty()) return -1;
        for (int i = 0; i < 128; i++) if (slug(PROGRAM_NAMES[i]).equals(q)) return i;
        // A word of the name starts with it (lowest number = most common instrument): "guitar" -> acoustic guitar
        for (int i = 0; i < 128; i++) if (("_" + slug(PROGRAM_NAMES[i])).contains("_" + q)) return i;
        for (int i = 0; i < 128; i++) if (slug(PROGRAM_NAMES[i]).contains(q)) return i;
        return -1;
    }

    /** Which noteblock instruments a General MIDI program is played with. */
    public static String noteblockInstruments(int program) {
        com.github.hhhzzzsss.songplayer.song.Instrument[] list = MidiConverter.instrumentMap.get(program);
        if (list == null) return "";
        StringBuilder sb = new StringBuilder();
        for (com.github.hhhzzzsss.songplayer.song.Instrument i : list) {
            if (i.instrumentId >= 16 && !CopperSupport.isSupported()) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(i.name().toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    /** A name without spaces for a device, used by the command and its autocompletion. */
    public static String deviceSlug(MidiDevice.Info info) {
        return slug(info.getName());
    }

    /** MIDI devices that can send notes (keyboards, synths, MIDI interfaces). */
    public static List<MidiDevice.Info> listInputs() {
        List<MidiDevice.Info> inputs = new ArrayList<>();
        for (MidiDevice.Info info : MidiSystem.getMidiDeviceInfo()) {
            try {
                MidiDevice d = MidiSystem.getMidiDevice(info);
                if (d instanceof Sequencer || d instanceof Synthesizer) continue;
                if (d.getMaxTransmitters() != 0) inputs.add(info);
            } catch (MidiUnavailableException ignored) {
            }
        }
        return inputs;
    }

    public static String describe(MidiDevice.Info info) {
        String desc = info.getDescription();
        return info.getName() + (desc != null && !desc.isBlank() && !desc.equals(info.getName()) ? " (" + desc + ")" : "");
    }

    /** Finds an input by its number in listInputs() (starting at 1) or by part of its name. */
    public static MidiDevice.Info findInput(String query) {
        List<MidiDevice.Info> inputs = listInputs();
        try {
            int n = Integer.parseInt(query.trim());
            return n >= 1 && n <= inputs.size() ? inputs.get(n - 1) : null;
        } catch (NumberFormatException ignored) {
        }
        String q = slug(query);
        for (MidiDevice.Info info : inputs) {
            if (deviceSlug(info).equals(q)) return info;
        }
        for (MidiDevice.Info info : inputs) {
            if (slug(describe(info)).contains(q)) return info;
        }
        return null;
    }

    public static boolean isActive() {
        return device != null;
    }

    public static boolean isLiveSong(Song song) {
        return song != null && song == liveSong;
    }

    /**
     * Opens the device and returns a song that makes SongHandler build every noteblock that the instrument can play.
     * @param program the General MIDI instrument (0-127) used to choose noteblock instruments, until the device sends its own
     */
    public static Song start(MidiDevice.Info info, int program) throws MidiUnavailableException {
        boolean sameDevice = device != null && device.isOpen() && sameInfo(info, currentInfo);
        if (!sameDevice) {
            close();
            MidiDevice d = MidiSystem.getMidiDevice(info);
            d.open();
            Transmitter t;
            try {
                t = d.getTransmitter();
            } catch (MidiUnavailableException e) {
                d.close();
                throw e;
            }
            t.setReceiver(new Receiver() {
                @Override
                public void send(MidiMessage message, long timeStamp) {
                    onMessage(message);
                }
                @Override
                public void close() {}
            });
            device = d;
            transmitter = t;
            currentInfo = info;
            notesReceived = 0;
            notesMissing = 0;
            disconnected = false;
            startWatcher(d, info);
        }
        baseProgram = program;
        java.util.Arrays.fill(programs, program);
        pendingNotes.clear();
        heldNotes.clear();
        java.util.Arrays.fill(pedalDown, false);

        Song song = new Song("Live MIDI: " + info.getName());
        song.length = Long.MAX_VALUE / 4; // never ends
        song.name = "Live MIDI: " + info.getName() + " (" + PROGRAM_NAMES[program] + ")";
        if (splitPoint >= 0) song.name += " + " + PROGRAM_NAMES[lowProgram] + " under " + noteName(splitPoint);
        // Every note the chosen instrument(s) (and the drums) can play needs a noteblock
        for (int pitch = 0; pitch < 128; pitch++) {
            Note n = MidiConverter.getMidiInstrumentNote(program, pitch, 100, 0);
            if (n != null) song.requiredNotes[n.noteId] = true;
            if (splitPoint >= 0) {
                Note low = MidiConverter.getMidiInstrumentNote(lowProgram, pitch, 100, 0);
                if (low != null) song.requiredNotes[low.noteId] = true;
            }
            Note p = MidiConverter.getMidiPercussionNote(pitch, 100, 0);
            if (p != null) song.requiredNotes[p.noteId] = true;
        }
        song.originalNoteCount = 0; // nothing for the note limiter to do
        liveSong = song;
        return song;
    }

    private static void onMessage(MidiMessage message) {
        if (!(message instanceof ShortMessage sm)) return;
        int channel = sm.getChannel();
        java.util.List<long[]> rec = recording;
        if (rec != null && sm.getCommand() >= 0x80 && sm.getCommand() < 0xF0) { // notes, controls, instruments (no clock)
            synchronized (rec) {
                rec.add(new long[]{System.nanoTime(), sm.getCommand(), channel, sm.getData1(), sm.getData2()});
            }
        }
        switch (sm.getCommand()) {
            case ShortMessage.PROGRAM_CHANGE -> programs[channel] = sm.getData1();
            case ShortMessage.CONTROL_CHANGE -> {
                if (sm.getData1() == 64) { // sustain pedal
                    pedalDown[channel] = sm.getData2() >= 64;
                    if (!pedalDown[channel]) {
                        // pedal released: forget the notes that were only held by the pedal
                        heldNotes.entrySet().removeIf(e -> (e.getKey() >> 7) == channel && e.getValue()[2] == 1);
                    }
                }
            }
            case ShortMessage.NOTE_OFF -> release(channel, sm.getData1());
            case ShortMessage.NOTE_ON -> {
                if (sm.getData2() == 0) { // note on with velocity 0 means note off
                    release(channel, sm.getData1());
                    return;
                }
                int key = sm.getData1();
                Note note;
                if (channel == 9) {
                    note = MidiConverter.getMidiPercussionNote(key, 100, 0);
                } else {
                    int pitch = Math.max(0, Math.min(127, key + transpose));
                    boolean low = splitPoint >= 0 && key < splitPoint;
                    int program = low ? lowProgram : programs[channel];
                    note = MidiConverter.getMidiInstrumentNote(program, pitch, 100, 0);
                    Song song = liveSong;
                    // The device switched to an instrument whose noteblocks weren't built: use the base instrument instead
                    if (song != null && (note == null || !song.requiredNotes[note.noteId])) {
                        note = MidiConverter.getMidiInstrumentNote(low ? lowProgram : baseProgram, pitch, 100, 0);
                    }
                }
                Song song = liveSong;
                notesReceived++;
                if (note != null && song != null && song.requiredNotes[note.noteId]) {
                    long now = System.nanoTime();
                    pendingNotes.add(new long[]{note.noteId, now});
                    if (channel != 9) heldNotes.put(channel * 128 + key, new long[]{note.noteId, now, 0});
                } else {
                    notesMissing++; // out of the range of the noteblocks
                }
            }
            default -> {}
        }
    }

    private static void release(int channel, int key) {
        int k = channel * 128 + key;
        if (pedalDown[channel]) {
            long[] h = heldNotes.get(k);
            if (h != null) h[2] = 1; // still held by the pedal
        } else {
            heldNotes.remove(k);
        }
    }

    /** Plays the pending notes; called every frame while the live song is playing. */
    public static void playPending(Stage stage, java.util.function.Consumer<net.minecraft.core.BlockPos> attack) {
        long now = System.nanoTime();
        long[] pending;
        while ((pending = pendingNotes.poll()) != null) {
            if (now - pending[1] > MAX_DELAY_NANOS) continue; // too late, it would sound out of time
            net.minecraft.core.BlockPos bp = stage.noteblockPositions.get((int) pending[0]);
            if (bp == null) { // didn't fit in the stage
                notesMissing++;
                continue;
            }
            attack.accept(bp);
        }
        // Metronome
        int bpm = metronomeBpm;
        if (bpm > 0) {
            if (metronomeStart == 0) {
                metronomeStart = now;
                metronomeBeat = -1;
            }
            long beat = (now - metronomeStart) / (60_000_000_000L / bpm);
            if (beat != metronomeBeat) {
                metronomeBeat = beat;
                boolean accent = metronomeBeatsPerBar > 0 && beat % metronomeBeatsPerBar == 0;
                Note click = MidiConverter.getMidiPercussionNote(accent ? 76 : 77, 100, 0); // high / low wood block
                if (click != null) {
                    net.minecraft.core.BlockPos bp = stage.noteblockPositions.get(click.noteId);
                    if (bp != null) attack.accept(bp);
                }
            }
        } else {
            metronomeStart = 0;
        }
        // Sustain: noteblock sounds are short, replay the notes that are still held
        if (sustain && !heldNotes.isEmpty()) {
            int setting = com.github.hhhzzzsss.songplayer.song.RenderSettings.sustainInterval();
            for (long[] h : heldNotes.values()) {
                int noteId = (int) h[0];
                long interval = setting > 0 ? Math.max(50, setting)
                        : Math.max(50, com.github.hhhzzzsss.songplayer.song.NoteLimiter.durationOf(noteId) * 9 / 10);
                if ((now - h[1]) / 1_000_000L >= interval) {
                    net.minecraft.core.BlockPos bp = stage.noteblockPositions.get(noteId);
                    if (bp != null) attack.accept(bp);
                    h[1] = now;
                }
            }
        }
    }

    /** Discards notes received while not playing (during building for example). */
    public static void discardPending() {
        pendingNotes.clear();
    }

    // Unplugging the device doesn't tell Java anything: a watcher checks every second that it is still connected
    private static volatile boolean disconnected = false;

    /** Two device infos describe the same device (the objects change each time the devices are listed). */
    public static boolean sameInfo(MidiDevice.Info a, MidiDevice.Info b) {
        if (a == null || b == null) return false;
        return a.getName().equals(b.getName()) && a.getDescription().equals(b.getDescription())
                && a.getVendor().equals(b.getVendor()) && a.getVersion().equals(b.getVersion());
    }

    private static void startWatcher(MidiDevice d, MidiDevice.Info info) {
        Thread watcher = new Thread(() -> {
            while (device == d) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return;
                }
                if (device != d) return;
                boolean present = false;
                for (MidiDevice.Info i : MidiSystem.getMidiDeviceInfo()) {
                    if (sameInfo(i, info)) { present = true; break; }
                }
                if (!present) {
                    disconnected = true;
                    return;
                }
            }
        }, "SongPlayer MIDI device watcher");
        watcher.setDaemon(true);
        watcher.start();
    }

    /** True once if the live device was unplugged since the last call. */
    public static boolean pollDisconnected() {
        if (!disconnected) return false;
        disconnected = false;
        return true;
    }

    /** Closes the device and waits for it (at most timeoutMs), used when the game closes. */
    public static void closeAndWait(long timeoutMs) {
        Thread closer = close();
        if (closer != null) {
            try {
                closer.join(timeoutMs);
            } catch (InterruptedException ignored) {
            }
        }
    }

    public static Thread close() {
        if (recording != null) {
            try {
                java.nio.file.Path saved = stopRecording();
                if (saved != null) Util.showChatMessage("§6Recording saved: §3" + saved);
            } catch (Exception e) {
                Util.showChatMessage("§cCould not save the recording: §4" + e.getMessage());
            }
        }
        heldNotes.clear();
        // Close in another thread: closing a device that was unplugged can take a while, the game mustn't freeze.
        // It has to happen though, or Java's MIDI thread keeps running and the game can't close.
        Transmitter t = transmitter;
        MidiDevice d = device;
        transmitter = null;
        device = null;
        currentInfo = null;
        liveSong = null;
        pendingNotes.clear();
        if (t == null && d == null) return null;
        Thread closer = new Thread(() -> {
            try { if (t != null) t.close(); } catch (Throwable ignored) {}
            try { if (d != null) d.close(); } catch (Throwable ignored) {}
        }, "SongPlayer MIDI device closer");
        closer.setDaemon(true);
        closer.start();
        return closer;
    }

    private static final String[] NOTE_NAMES = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};

    /** 60 -> "C4" */
    public static String noteName(int midi) {
        return NOTE_NAMES[midi % 12] + (midi / 12 - 1);
    }

    /** "C4", "f#3", "Bb2" or a MIDI number -> MIDI note, or -1. */
    public static int parseNote(String s) {
        String t = s.trim();
        try {
            int n = Integer.parseInt(t);
            return n >= 0 && n <= 127 ? n : -1;
        } catch (NumberFormatException ignored) {
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)([a-g])([#b]?)(-?\\d)").matcher(t);
        if (!m.matches()) return -1;
        int base = "c d ef g a b".indexOf(Character.toLowerCase(m.group(1).charAt(0)));
        if (m.group(2).equals("#")) base++;
        else if (m.group(2).equalsIgnoreCase("b")) base--;
        int midi = (Integer.parseInt(m.group(3)) + 1) * 12 + base;
        return midi >= 0 && midi <= 127 ? midi : -1;
    }

    public static boolean isRecording() {
        return recording != null;
    }

    public static void startRecording() {
        recordingStart = System.nanoTime();
        recording = new java.util.ArrayList<>();
    }

    /** Saves what was played since startRecording as a MIDI file in songs/recordings, and returns its path. */
    public static java.nio.file.Path stopRecording() throws Exception {
        java.util.List<long[]> rec = recording;
        recording = null;
        if (rec == null) return null;
        javax.sound.midi.Sequence seq = new javax.sound.midi.Sequence(javax.sound.midi.Sequence.PPQ, 480);
        javax.sound.midi.Track track = seq.createTrack();
        // 120 BPM: a quarter note is 500 ms, so a tick is 500/480 ms
        javax.sound.midi.MetaMessage tempo = new javax.sound.midi.MetaMessage(0x51, new byte[]{0x07, (byte) 0xA1, 0x20}, 3);
        track.add(new javax.sound.midi.MidiEvent(tempo, 0));
        for (int ch = 0; ch < 16; ch++) {
            if (ch == 9) continue;
            track.add(new javax.sound.midi.MidiEvent(new ShortMessage(ShortMessage.PROGRAM_CHANGE, ch, programs[ch], 0), 0));
        }
        synchronized (rec) {
            for (long[] e : rec) {
                long ms = (e[0] - recordingStart) / 1_000_000L;
                long tick = ms * 480 / 500;
                track.add(new javax.sound.midi.MidiEvent(new ShortMessage((int) e[1], (int) e[2], (int) e[3], (int) e[4]), tick));
            }
        }
        java.nio.file.Path dir = com.github.hhhzzzsss.songplayer.SongPlayer.SONG_DIR.resolve("recordings");
        java.nio.file.Files.createDirectories(dir);
        String name = "live-" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".mid";
        java.nio.file.Path file = dir.resolve(name);
        MidiSystem.write(seq, 1, file.toFile());
        return com.github.hhhzzzsss.songplayer.SongPlayer.SONG_DIR.relativize(file);
    }

    public static MidiDevice.Info getCurrentInfo() {
        return currentInfo;
    }

    public static int getBaseProgram() {
        return baseProgram;
    }
}
