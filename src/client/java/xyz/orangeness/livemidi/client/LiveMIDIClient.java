package xyz.orangeness.livemidi.client;

import net.fabricmc.api.ClientModInitializer;

public class LiveMIDIClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		LiveMidiController.getInstance().initialize();
	}
}
