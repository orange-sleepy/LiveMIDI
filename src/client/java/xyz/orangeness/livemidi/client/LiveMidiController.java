package xyz.orangeness.livemidi.client;

import com.github.hhhzzzsss.songplayer.Config;
import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.github.hhhzzzsss.songplayer.song.Instrument;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.text.Text;
import xyz.orangeness.livemidi.client.command.LiveMidiCommand;
import xyz.orangeness.livemidi.client.config.LiveMidiLanguage;
import xyz.orangeness.livemidi.client.midi.MidiDeviceManager;
import xyz.orangeness.livemidi.client.playing.LiveSongPlayer;
import xyz.orangeness.livemidi.client.ui.LiveMidiText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class LiveMidiController {
	private static final LiveMidiController INSTANCE = new LiveMidiController();
	private static final List<String> BOOLEAN_SUGGESTIONS = List.of("on", "off");
	private static final List<String> STAGE_SUGGESTIONS = List.of("default", "wide", "spherical");
	private static final List<String> LANGUAGE_SUGGESTIONS = List.of("en", "fr");

	private final MidiDeviceManager midiDeviceManager = new MidiDeviceManager();
	private final LiveSongPlayer liveSongPlayer = LiveSongPlayer.getInstance();
	private boolean waitingForStage;
	private boolean initialized;

	private LiveMidiController() {
	}

	public static LiveMidiController getInstance() {
		return INSTANCE;
	}

	public void initialize() {
		if (initialized) {
			return;
		}

		initialized = true;
		liveSongPlayer.setForcedInstrument(null);
		ClientTickEvents.END_CLIENT_TICK.register(client -> onClientTick());
		ClientCommandRegistrationCallback.EVENT
				.register((dispatcher, registryAccess) -> LiveMidiCommand.register(dispatcher));
	}

	public LiveMidiLanguage getLanguage() {
		return LiveMidiLanguage.fromCode(Config.getConfig().language);
	}

	private void onClientTick() {
		if (liveSongPlayer.shouldResetBecauseWorldIsUnavailable()) {
			waitingForStage = false;
			midiDeviceManager.stopListening();
			liveSongPlayer.resetForWorldChange();
		}

		liveSongPlayer.tick();
		com.github.hhhzzzsss.songplayer.playing.ProgressDisplay.getInstance().onTick();

		if (waitingForStage && liveSongPlayer.isReady()) {
			waitingForStage = false;
			if (midiDeviceManager.startListening(liveSongPlayer)) {
				sendSuccess("listening", midiDeviceManager.getSelectedDeviceLabel());
			} else {
				sendErrorRaw(midiDeviceManager.getLastError());
			}
		}
	}

	public void listDevices() {
		List<String> devices = midiDeviceManager.getDeviceSummaries();
		if (devices.isEmpty()) {
			sendError("no_devices");
			return;
		}

		sendInfo("list_devices");
		for (String device : devices) {
			liveSongPlayer.sendClientMessage(LiveMidiText.rawInfo(device));
		}
	}

	public void selectDevice(int index) {
		if (midiDeviceManager.selectDevice(index)) {
			sendSuccess("selected_device", midiDeviceManager.getSelectedDeviceLabel());
		} else {
			sendErrorRaw(midiDeviceManager.getLastError());
		}
	}

	public void start() {
		if (waitingForStage || midiDeviceManager.isListening() || liveSongPlayer.isSessionActive()) {
			sendInfo("already_active");
			return;
		}

		if (!midiDeviceManager.ensureSelectedDevice()) {
			sendErrorRaw(midiDeviceManager.getLastError());
			return;
		}

		if (!liveSongPlayer.beginStageBuild()) {
			return;
		}

		if (liveSongPlayer.isReady()) {
			if (midiDeviceManager.startListening(liveSongPlayer)) {
				sendSuccess("listening", midiDeviceManager.getSelectedDeviceLabel());
			} else {
				sendErrorRaw(midiDeviceManager.getLastError());
			}
			return;
		}

		waitingForStage = true;
		sendInfo("waiting_build");
	}

	public void stop() {
		if (!waitingForStage && !midiDeviceManager.isListening() && !liveSongPlayer.isSessionActive()) {
			sendInfo("not_active");
			return;
		}

		stopSession(true);
	}

	public void setInstrumentOverride(String instrumentName) {
		String normalized = instrumentName.toLowerCase(Locale.ROOT).replace('-', '_');
		if ("auto".equals(normalized)) {
			liveSongPlayer.setForcedInstrument(null);
			sendSuccess("auto_instrument");
			return;
		}

		Instrument instrument = parseInstrument(normalized);
		if (instrument == null) {
			sendError("unknown_instrument", instrumentName);
			return;
		}

		liveSongPlayer.setForcedInstrument(instrument);
		sendSuccess("forced_instrument", instrument.name().toLowerCase(Locale.ROOT));
	}

	public void toggleInstrumentAuto() {
		if (liveSongPlayer.getForcedInstrument() == null) {
			liveSongPlayer.setForcedInstrument(Instrument.HARP);
			sendSuccess("forced_instrument", "harp");
		} else {
			liveSongPlayer.setForcedInstrument(null);
			sendSuccess("auto_instrument");
		}
	}

	public void toggleFakePlayer(Boolean explicit) {
		boolean enabled = explicit == null ? !Config.getConfig().showFakePlayer : explicit;
		Config.getConfig().showFakePlayer = enabled;
		Config.saveConfigWithErrorHandling();
		sendToggle("Fake player", enabled);
	}

	public void toggleRotate(Boolean explicit) {
		boolean enabled = explicit == null ? !Config.getConfig().rotate : explicit;
		Config.getConfig().rotate = enabled;
		Config.saveConfigWithErrorHandling();
		sendToggle("Rotate", enabled);
	}

	public void toggleSwing(Boolean explicit) {
		boolean enabled = explicit == null ? !Config.getConfig().swing : explicit;
		Config.getConfig().swing = enabled;
		Config.saveConfigWithErrorHandling();
		sendToggle("Swing", enabled);
	}

	public void toggleNoclip(Boolean explicit) {
		boolean enabled = explicit == null ? !Config.getConfig().flightNoclip : explicit;
		Config.getConfig().flightNoclip = enabled;
		Config.saveConfigWithErrorHandling();
		sendToggle("Flight noclip", enabled);
	}

	public void setStageType(String stageName) {
		Stage.StageType stageType = switch (stageName.toLowerCase(Locale.ROOT)) {
			case "default" -> Stage.StageType.DEFAULT;
			case "wide" -> Stage.StageType.WIDE;
			case "spherical", "sphere" -> Stage.StageType.SPHERICAL;
			default -> null;
		};

		if (stageType == null) {
			sendError("unknown_stage", stageName);
			return;
		}

		Config.getConfig().stageType = stageType;
		Config.saveConfigWithErrorHandling();
		liveSongPlayer.markStageLayoutDirty();
		sendSuccess("stage_set", stageName.toLowerCase(Locale.ROOT));
	}

	public void setVelocityThreshold(int threshold) {
		Config.getConfig().velocityThreshold = threshold;
		Config.saveConfigWithErrorHandling();
		sendSuccess("velocity_set", Integer.toString(threshold));
	}

	public void setLanguage(String code) {
		LiveMidiLanguage language = LiveMidiLanguage.fromCode(code);
		Config.getConfig().language = language.code();
		Config.saveConfigWithErrorHandling();
		sendSuccess("language_set", language.label());
	}

	public void status() {
		sendInfo("status_title");
		liveSongPlayer.sendClientMessage(LiveMidiText.labeled(getLanguage(),
				LiveMidiText.tr(getLanguage(), "device_label"), midiDeviceManager.getSelectedDeviceLabel()));
		liveSongPlayer.sendClientMessage(LiveMidiText.labeled(getLanguage(),
				LiveMidiText.tr(getLanguage(), "listening_label"), yesNo(midiDeviceManager.isListening())));
		liveSongPlayer
				.sendClientMessage(LiveMidiText.labeled(getLanguage(), LiveMidiText.tr(getLanguage(), "stage_label"),
						liveSongPlayer.isBuilding() ? "building" : liveSongPlayer.isReady() ? "ready" : "inactive"));
		liveSongPlayer.sendClientMessage(LiveMidiText.labeled(getLanguage(),
				LiveMidiText.tr(getLanguage(), "language_label"), getLanguage().label()));
	}

	public void showHelp() {
		liveSongPlayer.sendClientMessage(Text.literal(
				"!start, !stop, !status, !device list, !device select <id>, !instrument <auto|name>, !language <en|fr>, !fakeplayer, !rotate, !swing, !noclip, !stage <default|wide|spherical>, !velocity <0-127>")
				.formatted(net.minecraft.util.Formatting.YELLOW));
	}

	public void notifyServerMoved() {
		sendAlert("server_moved", net.minecraft.util.Formatting.RED);
	}

	public List<String> getDeviceIndexSuggestions() {
		return midiDeviceManager.getDeviceIndexSuggestions();
	}

	public List<String> getBooleanSuggestions() {
		return BOOLEAN_SUGGESTIONS;
	}

	public List<String> getStageSuggestions() {
		return STAGE_SUGGESTIONS;
	}

	public List<String> getLanguageSuggestions() {
		return LANGUAGE_SUGGESTIONS;
	}

	public List<String> getInstrumentSuggestions() {
		List<String> suggestions = new ArrayList<>();
		suggestions.add("auto");
		for (Instrument instrument : Instrument.values()) {
			suggestions.add(instrument.name().toLowerCase(Locale.ROOT));
		}
		return suggestions;
	}

	public LiveSongPlayer getLiveSongPlayer() {
		return liveSongPlayer;
	}

	public MidiDeviceManager getMidiDeviceManager() {
		return midiDeviceManager;
	}

	public void stopForWorldChange() {
		stopSession(false);
		liveSongPlayer.resetForWorldChange();
	}

	private String yesNo(boolean value) {
		return LiveMidiText.tr(getLanguage(), value ? "yes" : "no");
	}

	private void stopSession(boolean announce) {
		waitingForStage = false;
		midiDeviceManager.stopListening();
		liveSongPlayer.stop();
		if (announce) {
			sendInfo("stopped");
		}
	}

	private void sendInfo(String key, Object... args) {
		liveSongPlayer.sendClientMessage(LiveMidiText.info(getLanguage(), key, args));
	}

	private void sendSuccess(String key, Object... args) {
		liveSongPlayer.sendClientMessage(LiveMidiText.success(getLanguage(), key, args));
	}

	private void sendError(String key, Object... args) {
		liveSongPlayer.sendClientMessage(LiveMidiText.error(getLanguage(), key, args));
	}

	private void sendErrorRaw(String message) {
		liveSongPlayer.sendClientMessage(Text.empty()
				.append(Text.literal("[LiveMIDI] ").formatted(net.minecraft.util.Formatting.DARK_AQUA))
				.append(Text.literal(message).formatted(net.minecraft.util.Formatting.RED)));
	}

	public void sendAlert(String key, net.minecraft.util.Formatting color, Object... args) {
		com.github.hhhzzzsss.songplayer.Util.showActionBar(LiveMidiText.actionBar(getLanguage(), key, color, args));
	}

	private void sendToggle(String label, boolean enabled) {
		if (enabled) {
			liveSongPlayer.sendClientMessage(LiveMidiText.success(getLanguage(), "toggle_on", label));
		} else {
			liveSongPlayer.sendClientMessage(LiveMidiText.info(getLanguage(), "toggle_off", label));
		}
	}

	private Instrument parseInstrument(String name) {
		return switch (name) {
			case "drum", "drums", "kick", "basedrum" -> Instrument.BASEDRUM;
			case "snare" -> Instrument.SNARE;
			case "hat", "hihat" -> Instrument.HAT;
			case "harp", "piano" -> Instrument.HARP;
			case "bass" -> Instrument.BASS;
			case "flute" -> Instrument.FLUTE;
			case "bell" -> Instrument.BELL;
			case "guitar" -> Instrument.GUITAR;
			case "chime" -> Instrument.CHIME;
			case "xylophone" -> Instrument.XYLOPHONE;
			case "iron_xylophone" -> Instrument.IRON_XYLOPHONE;
			case "cow_bell" -> Instrument.COW_BELL;
			case "didgeridoo" -> Instrument.DIDGERIDOO;
			case "bit" -> Instrument.BIT;
			case "banjo" -> Instrument.BANJO;
			case "pling" -> Instrument.PLING;
			default -> null;
		};
	}
}
