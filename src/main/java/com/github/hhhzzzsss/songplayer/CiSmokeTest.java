package com.github.hhhzzzsss.songplayer;

import com.github.hhhzzzsss.songplayer.conversion.MidiConverter;
import com.github.hhhzzzsss.songplayer.gui.ConfigScreen;
import com.github.hhhzzzsss.songplayer.playing.NoNbtBlocks;
import com.github.hhhzzzsss.songplayer.playing.ProgressDisplay;
import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.github.hhhzzzsss.songplayer.song.Note;
import com.github.hhhzzzsss.songplayer.song.NoteLimiter;
import com.github.hhhzzzsss.songplayer.song.Song;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.MixinEnvironment;

import javax.sound.midi.MetaMessage;
import javax.sound.midi.MidiEvent;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Track;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

/**
 * Automated verification runner.
 * - LIVEMIDI_CI_TEST=1  : fast startup smoke test at the title screen (NoNbtBlocks + Mixin audit).
 * - LIVEMIDI_AUTO_TEST=1: full end-to-end automated test (opens ConfigScreen, loads a singleplayer world,
 *   tests MIDI/NoteLimiter core, normal build + playback + Bossbar + $pause/$resume/$goto + $stop cleanup,
 *   then no-NBT build + cleanup, restores user config, prints LIVEMIDI_CI_OK and exits).
 */
public final class CiSmokeTest {
	private static final boolean AUTO_MODE = System.getenv("LIVEMIDI_AUTO_TEST") != null
			|| "full".equalsIgnoreCase(System.getenv("LIVEMIDI_CI_TEST"));
	private static final boolean ENABLED = AUTO_MODE || System.getenv("LIVEMIDI_CI_TEST") != null;

	private enum Phase {
		WAIT_TITLE,
		TEST_CONFIG_SCREEN,
		WAIT_WORLD,
		NORMAL_WAIT_BUILD,
		NORMAL_PLAY,
		NORMAL_PAUSED,
		NORMAL_RESUMED_BY_PAUSE,
		NORMAL_WAIT_CLEANUP,
		NONBT_WAIT_BUILD,
		NONBT_WAIT_CLEANUP,
		DONE
	}

	private static Phase phase = Phase.WAIT_TITLE;
	private static int phaseTicks = 0;
	private static long startMillis = 0L;
	private static long pausedAtTime = 0L;
	private static long resumedAtTime = 0L;

	// Saved user config to restore before exiting so test/SongPlayer/config.json is never altered
	private static boolean configSaved = false;
	private static boolean origUseBossBar;
	private static boolean origNoNbt;
	private static boolean origAutoCleanup;
	private static boolean origSurvivalOnly;
	private static double origPlaceSpeed;
	private static double origBreakSpeed;
	private static boolean origSustain;
	private static int origSustainInterval;
	private static int origMaxSim;

	private CiSmokeTest() {}

	private static Screen currentScreen() {
		return SongPlayer.MC.gui.screen();
	}

	private static void setCurrentScreen(Screen screen) {
		SongPlayer.MC.gui.setScreen(screen);
	}

	private static String findExistingWorld() throws Exception {
		List<LevelStorageSource.LevelDirectory> levels = SongPlayer.MC.getLevelSource().findLevelCandidates().levels();
		if (levels.isEmpty()) return null;
		for (LevelStorageSource.LevelDirectory d : levels) {
			if ("New World".equals(d.directoryName())) return d.directoryName();
		}
		return levels.get(0).directoryName();
	}

	private static void openWorld(String worldName) {
		SongPlayer.MC.createWorldOpenFlows().openWorld(worldName, () -> fail("openWorld was cancelled for " + worldName));
	}

	public static void onTick() {
		if (!ENABLED || phase == Phase.DONE) return;
		if (startMillis == 0L) {
			startMillis = System.currentTimeMillis();
		}
		if (System.currentTimeMillis() - startMillis > 120_000L) {
			fail("Timed out after 120s in phase " + phase);
		}

		Screen screen = currentScreen();
		if (screen != null && screen.getClass().getSimpleName().equals("LoadingErrorScreen")) {
			fail("the game showed a mod loading error or warning screen, see the log above");
		}

		if (AUTO_MODE) {
			SongPlayer.MC.options.pauseOnLostFocus = false;
			if (screen instanceof PauseScreen) {
				setCurrentScreen(null);
			}
		}

		try {
			switch (phase) {
				case WAIT_TITLE -> tickWaitTitle(screen);
				case TEST_CONFIG_SCREEN -> tickConfigScreen();
				case WAIT_WORLD -> tickWaitWorld();
				case NORMAL_WAIT_BUILD -> tickNormalWaitBuild();
				case NORMAL_PLAY -> tickNormalPlay();
				case NORMAL_PAUSED -> tickNormalPaused();
				case NORMAL_RESUMED_BY_PAUSE -> tickNormalResumed();
				case NORMAL_WAIT_CLEANUP -> tickNormalWaitCleanup();
				case NONBT_WAIT_BUILD -> tickNoNbtWaitBuild();
				case NONBT_WAIT_CLEANUP -> tickNoNbtWaitCleanup();
				case DONE -> {}
			}
		} catch (Throwable t) {
			t.printStackTrace();
			fail(t.toString());
		}
	}

	private static void enter(Phase next) {
		System.out.println("LIVEMIDI_AUTO phase -> " + next);
		phase = next;
		phaseTicks = 0;
	}

	private static void tickWaitTitle(Screen screen) throws Exception {
		boolean loaded = screen instanceof TitleScreen
				|| (screen != null && screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen"));
		if (!loaded) return;
		if (++phaseTicks < 30) return;

		verifyNoNbtBlocks();
		MixinEnvironment.getCurrentEnvironment().audit();
		System.out.println("LIVEMIDI_CI mixins & NoNbtBlocks OK");

		if (!AUTO_MODE) {
			System.out.println("LIVEMIDI_CI_OK reached the title screen and applied all mixins");
			System.out.flush();
			phase = Phase.DONE;
			Runtime.getRuntime().halt(0);
			return;
		}

		runCoreEngineChecks();
		setCurrentScreen(new ConfigScreen(new TitleScreen()));
		enter(Phase.TEST_CONFIG_SCREEN);
	}

	private static void tickConfigScreen() throws Exception {
		if (++phaseTicks < 5) return;
		setCurrentScreen(new TitleScreen());
		String worldName = findExistingWorld();
		if (worldName == null) {
			fail("No singleplayer world found in run/saves to run automated in-world test");
		}
		System.out.println("LIVEMIDI_AUTO opening world: " + worldName);
		openWorld(worldName);
		enter(Phase.WAIT_WORLD);
	}

	private static void tickWaitWorld() {
		if (SongPlayer.MC.level == null || SongPlayer.MC.player == null || SongPlayer.MC.gameMode == null) {
			return;
		}
		if (++phaseTicks < 35) return;

		saveUserConfig();
		Config c = Config.getConfig();
		c.noNbt = false;
		c.autoCleanup = true;
		c.survivalOnly = false;
		c.placeSpeed = 100.0;
		c.breakSpeed = 100.0;
		c.useBossBar = false;

		runCmd("settings bossBar on");
		check(c.useBossBar, "$settings bossBar on did not enable useBossBar");

		Song song = createCompactTestSong("autotest_normal", 8);
		SongHandler.getInstance().setSong(song);
		check(SongHandler.getInstance().currentSong != null, "setSong failed");
		enter(Phase.NORMAL_WAIT_BUILD);
	}

	private static void tickNormalWaitBuild() {
		SongHandler h = SongHandler.getInstance();
		if (++phaseTicks > 400) {
			fail("Normal build timed out (building=" + h.building + ", mode=" + SongPlayer.MC.gameMode.getPlayerMode() + ")");
		}
		if (h.currentSong == null) fail("Song disappeared during normal build");
		if (h.building || SongPlayer.MC.gameMode.getPlayerMode() != GameType.SURVIVAL) return;

		Stage st = h.stage;
		check(st != null && !st.noteblockPositions.isEmpty(), "Stage has no noteblocks after normal build");
		check(st.noteblockPosSet.size() == st.noteblockPositions.size(), "Stage.noteblockPosSet out of sync");
		int placedNoteBlocks = 0;
		for (BlockPos bp : st.noteblockPositions.values()) {
			if (SongPlayer.MC.level.getBlockState(bp).is(Blocks.NOTE_BLOCK)) placedNoteBlocks++;
		}
		check(placedNoteBlocks == st.noteblockPositions.size(),
				"Expected " + st.noteblockPositions.size() + " noteblocks in world, found " + placedNoteBlocks);
		check(ProgressDisplay.getInstance().isBossBarVisible(), "Bossbar not visible after normal build");

		System.out.println("LIVEMIDI_AUTO normal build OK (" + placedNoteBlocks + " noteblocks + bossbar)");
		enter(Phase.NORMAL_PLAY);
	}

	private static void tickNormalPlay() {
		if (++phaseTicks < 15) return;
		SongHandler h = SongHandler.getInstance();
		check(h.currentSong != null && h.currentSong.time > 0, "Song time did not advance during playback");

		runCmd("pause");
		check(h.userPaused, "$pause did not pause the song");
		pausedAtTime = h.currentSong.time;
		enter(Phase.NORMAL_PAUSED);
	}

	private static void tickNormalPaused() {
		if (++phaseTicks < 12) return;
		SongHandler h = SongHandler.getInstance();
		check(h.userPaused, "Song unpaused unexpectedly");
		check(h.currentSong.time == pausedAtTime,
				"Song time changed while paused: " + pausedAtTime + " -> " + h.currentSong.time);
		check(ProgressDisplay.getInstance().isBossBarVisible(), "Bossbar disappeared while paused");

		// Test relative $goto while paused
		runCmd("goto +5");
		check(h.currentSong.time >= pausedAtTime + 4500, "$goto +5 did not seek forward");

		// Second $pause must resume!
		resumedAtTime = h.currentSong.time;
		runCmd("pause");
		check(!h.userPaused, "Second $pause did not resume playback");
		enter(Phase.NORMAL_RESUMED_BY_PAUSE);
	}

	private static void tickNormalResumed() {
		if (++phaseTicks < 12) return;
		SongHandler h = SongHandler.getInstance();
		check(!h.userPaused && h.currentSong.time > resumedAtTime, "Song did not resume advancing after second $pause");

		// Test explicit $pause -> $resume
		runCmd("pause");
		check(h.userPaused, "$pause before $resume failed");
		runCmd("resume");
		check(!h.userPaused, "$resume did not resume playback");

		// Test $status, $songInfo, and live Bossbar toggle
		runCmd("status");
		runCmd("songInfo");
		runCmd("settings bossBar off");
		check(!Config.getConfig().useBossBar && !ProgressDisplay.getInstance().isBossBarVisible(),
				"$settings bossBar off did not remove bossbar");
		runCmd("settings bossBar on");
		check(Config.getConfig().useBossBar && ProgressDisplay.getInstance().isBossBarVisible(),
				"$settings bossBar on did not re-show bossbar");

		System.out.println("LIVEMIDI_AUTO playback controls ($pause/$resume/$goto/bossBar) OK");
		runCmd("stop");
		enter(Phase.NORMAL_WAIT_CLEANUP);
	}

	private static void tickNormalWaitCleanup() {
		SongHandler h = SongHandler.getInstance();
		if (++phaseTicks > 400) {
			fail("Normal cleanup timed out (cleaningUp=" + h.cleaningUp + ", dirty=" + h.dirty + ")");
		}
		if (!h.isIdle()) return;
		check(h.currentSong == null && !h.userPaused, "SongHandler not cleanly reset after $stop");
		check(!ProgressDisplay.getInstance().isBossBarVisible(), "Bossbar remained visible after $stop");

		// Now test No-NBT build mode
		Config c = Config.getConfig();
		c.noNbt = true;
		c.autoCleanup = true;
		Song noNbtSong = createCompactTestSong("autotest_nonbt", 4);
		h.setSong(noNbtSong);
		enter(Phase.NONBT_WAIT_BUILD);
	}

	private static void tickNoNbtWaitBuild() {
		SongHandler h = SongHandler.getInstance();
		if (++phaseTicks > 500) {
			fail("No-NBT build timed out (building=" + h.building + ", mode=" + SongPlayer.MC.gameMode.getPlayerMode() + ")");
		}
		if (h.currentSong == null) fail("Song disappeared during no-NBT build");
		if (h.building || SongPlayer.MC.gameMode.getPlayerMode() != GameType.SURVIVAL) return;

		Stage st = h.stage;
		check(st != null && !st.noteblockPositions.isEmpty(), "Stage has no noteblocks after no-NBT build");
		for (Map.Entry<Integer, BlockPos> e : st.noteblockPositions.entrySet()) {
			BlockPos bp = e.getValue();
			int expectedInst = e.getKey() / 25;
			check(SongPlayer.MC.level.getBlockState(bp).is(Blocks.NOTE_BLOCK), "Missing noteblock in no-NBT build at " + bp);
			int underInst = NoNbtBlocks.instrumentId(SongPlayer.MC.level.getBlockState(bp.below()));
			check(underInst == expectedInst, "Wrong base block under no-NBT noteblock: expected inst " + expectedInst + ", got " + underInst);
		}
		System.out.println("LIVEMIDI_AUTO no-NBT build OK (" + st.noteblockPositions.size() + " noteblocks verified)");
		runCmd("stop");
		enter(Phase.NONBT_WAIT_CLEANUP);
	}

	private static void tickNoNbtWaitCleanup() {
		SongHandler h = SongHandler.getInstance();
		if (++phaseTicks > 400) {
			fail("No-NBT cleanup timed out");
		}
		if (!h.isIdle()) return;

		restoreUserConfig();
		System.out.println("LIVEMIDI_CI_OK [mixins, configScreen, core, build, play, bossbar, pause/resume, goto, cleanup, noNbt]");
		System.out.flush();
		phase = Phase.DONE;
		Runtime.getRuntime().halt(0);
	}

	private static void runCmd(String commandWithoutPrefix) {
		String full = Config.getConfig().prefix + commandWithoutPrefix;
		boolean handled = CommandProcessor.processChatMessage(full);
		check(handled, "Command was not recognized: " + full);
	}

	private static Song createCompactTestSong(String name, int noteCount) {
		Song song = new Song(name);
		// Use distinct instruments (harp=0, bass=1, bell=5, flute=6) with low pitches (0..2) so no-NBT tuning is fast
		int[] noteIds = {0, 1, 25, 26, 125, 126, 150, 151};
		int count = Math.min(noteCount, noteIds.length);
		for (int i = 0; i < count; i++) {
			song.add(new Note(noteIds[i], i * 400L, (byte) 95));
		}
		// Keep song long enough (25s) so it does not finish while testing $pause/$goto/$resume
		song.add(new Note(noteIds[0], 25_000L, (byte) 95));
		song.length = 25_000L;
		return song;
	}

	private static void verifyNoNbtBlocks() {
		for (int id = 0; id < NoNbtBlocks.INSTRUMENT_COUNT; id++) {
			Block base = NoNbtBlocks.baseFor(id);
			if (base == null || NoNbtBlocks.instrumentId(base.defaultBlockState()) != id) {
				throw new IllegalStateException("No block for instrument " + id + " in the no-NBT build: " + base);
			}
		}
	}

	private static void runCoreEngineChecks() throws Exception {
		// 1. NoteLimiter: zero premature drops when under limit
		Song under = new Song("under");
		for (int i = 0; i < 30; i++) under.add(new Note(i, 100L, (byte) 80));
		check(NoteLimiter.limit(under, 50, 0) == 0 && under.size() == 30, "NoteLimiter dropped notes below limit");

		// 2. NoteLimiter: repeated note thinned evenly while preserving endpoints & peak <= max
		Song spam = new Song("spam");
		for (int i = 0; i < 20; i++) spam.add(new Note(12, i * 60L, (byte) 100));
		int removed = NoteLimiter.limit(spam, 5, 0);
		int peak = NoteLimiter.peak(spam.notes, 0);
		check(removed > 0 && peak <= 5 && spam.get(0).time == 0L && spam.get(spam.size() - 1).time == 19 * 60L,
				"NoteLimiter spam thinning check failed (removed=" + removed + ", peak=" + peak + ")");

		// 3. NoteLimiter: sustain repeats dropped before real attacks
		Song dense = new Song("dense");
		dense.add(new Note(24, 0L, (byte) 100, false));
		dense.add(new Note(25, 0L, (byte) 95, false));
		for (int i = 0; i < 15; i++) dense.add(new Note(1 + i, 0L, (byte) 90, true));
		for (int i = 0; i < 8; i++) dense.add(new Note(50 + i, 0L, (byte) 30, false));
		NoteLimiter.limit(dense, 10, 0);
		check(NoteLimiter.peak(dense.notes, 0) <= 10, "NoteLimiter dense peak > 10");
		for (Note n : dense.notes) {
			check(!n.isSustain, "NoteLimiter kept sustain repeat over real attack");
		}

		// 4. MidiConverter: CC 64 sustain pedal + tempo + binary search setTime + Util.parseTime
		Sequence seq = new Sequence(Sequence.PPQ, 480);
		Track tr = seq.createTrack();
		MetaMessage tempo = new MetaMessage();
		tempo.setMessage(0x51, new byte[]{0x07, (byte) 0xA1, 0x20}, 3);
		tr.add(new MidiEvent(tempo, 0));
		tr.add(new MidiEvent(new ShortMessage(ShortMessage.CONTROL_CHANGE, 0, 64, 127), 0));
		tr.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_ON, 0, 60, 100), 0));
		tr.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_OFF, 0, 60, 0), 240));
		tr.add(new MidiEvent(new ShortMessage(ShortMessage.CONTROL_CHANGE, 0, 64, 0), 1920));
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		MidiSystem.write(seq, 1, baos);

		Config c = Config.getConfig();
		boolean prevSustain = c.sustain;
		int prevGap = c.sustainInterval;
		try {
			c.sustain = true;
			c.sustainInterval = 300;
			Song midiSong = MidiConverter.getSongFromBytes(baos.toByteArray(), "autotest.mid");
			check(midiSong.size() >= 4 && !midiSong.get(0).isSustain && midiSong.get(1).isSustain,
					"MidiConverter CC 64 sustain check failed");
			midiSong.setTime(650L);
			check(midiSong.time == 650L && midiSong.get(midiSong.position).time >= 650L, "Song.setTime binary search failed");
		} finally {
			c.sustain = prevSustain;
			c.sustainInterval = prevGap;
		}
		check(Util.parseTime("1:30") == 90000L && Util.parseTime("90") == 90000L && Util.parseTime("12.5s") == 12500L,
				"Util.parseTime check failed");
		System.out.println("LIVEMIDI_AUTO core engine checks OK");
	}

	private static void saveUserConfig() {
		if (configSaved) return;
		Config c = Config.getConfig();
		origUseBossBar = c.useBossBar;
		origNoNbt = c.noNbt;
		origAutoCleanup = c.autoCleanup;
		origSurvivalOnly = c.survivalOnly;
		origPlaceSpeed = c.placeSpeed;
		origBreakSpeed = c.breakSpeed;
		origSustain = c.sustain;
		origSustainInterval = c.sustainInterval;
		origMaxSim = c.maxSimultaneousNotes;
		configSaved = true;
	}

	private static void restoreUserConfig() {
		if (!configSaved) return;
		Config c = Config.getConfig();
		c.useBossBar = origUseBossBar;
		c.noNbt = origNoNbt;
		c.autoCleanup = origAutoCleanup;
		c.survivalOnly = origSurvivalOnly;
		c.placeSpeed = origPlaceSpeed;
		c.breakSpeed = origBreakSpeed;
		c.sustain = origSustain;
		c.sustainInterval = origSustainInterval;
		c.maxSimultaneousNotes = origMaxSim;
		try {
			Config.saveConfig();
		} catch (Exception ignored) {}
	}

	private static void check(boolean cond, String message) {
		if (!cond) throw new IllegalStateException(message);
	}

	private static void fail(String message) {
		restoreUserConfig();
		System.out.println("LIVEMIDI_CI_FAIL " + message);
		System.out.flush();
		phase = Phase.DONE;
		Runtime.getRuntime().halt(1);
	}
}
