package com.github.hhhzzzsss.songplayer;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * Startup test for GitHub Actions. Only active when the LIVEMIDI_CI_TEST environment variable is set:
 * waits for the title screen, applies every mixin of the game (so a broken mixin fails here instead of
 * in a player's game), prints the result and quits.
 */
public final class CiSmokeTest {
	private static final boolean ENABLED = System.getenv("LIVEMIDI_CI_TEST") != null;
	private static int titleScreenTicks = 0;

	private CiSmokeTest() {}

	public static void onTick() {
		if (!ENABLED) return;
		Object screen = SongPlayer.MC.gui.screen();
		// A mod loading error or warning screen means players would see it too
		if (screen != null && screen.getClass().getSimpleName().equals("LoadingErrorScreen")) {
			System.out.println("LIVEMIDI_CI_FAIL the game showed a mod loading error or warning screen, see the log above");
			System.out.flush();
			Runtime.getRuntime().halt(1);
		}
		// A new game shows the accessibility screen once before the title screen
		boolean loaded = screen instanceof TitleScreen
				|| (screen != null && screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen"));
		if (!loaded) return;
		if (++titleScreenTicks < 40) return; // let the title screen settle for 2 seconds
		try {
			// Every instrument needs a block for the no-NBT stage, and that block must give the right instrument
			for (int id = 0; id < com.github.hhhzzzsss.songplayer.playing.NoNbtBlocks.INSTRUMENT_COUNT; id++) {
				net.minecraft.world.level.block.Block base = com.github.hhhzzzsss.songplayer.playing.NoNbtBlocks.baseFor(id);
				if (base == null || com.github.hhhzzzsss.songplayer.playing.NoNbtBlocks.instrumentId(base.defaultBlockState()) != id) {
					throw new IllegalStateException("No block for instrument " + id + " in the no-NBT build: " + base);
				}
				System.out.println("LIVEMIDI_CI no-NBT instrument " + id + " -> " + base);
			}
			MixinEnvironment.getCurrentEnvironment().audit();
			System.out.println("LIVEMIDI_CI_OK reached the title screen and applied all mixins");
			System.out.flush();
			Runtime.getRuntime().halt(0);
		} catch (Throwable t) {
			t.printStackTrace();
			System.out.println("LIVEMIDI_CI_FAIL " + t);
			System.out.flush();
			Runtime.getRuntime().halt(1);
		}
	}
}
