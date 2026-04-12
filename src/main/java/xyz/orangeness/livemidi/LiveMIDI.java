package xyz.orangeness.livemidi;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LiveMIDI implements ModInitializer {
	public static final String MOD_ID = "livemidi";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("LiveMIDI common bootstrap ready");
	}
}
