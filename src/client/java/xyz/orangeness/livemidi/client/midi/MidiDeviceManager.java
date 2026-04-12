package xyz.orangeness.livemidi.client.midi;

import com.github.hhhzzzsss.songplayer.Config;
import xyz.orangeness.livemidi.client.playing.LiveSongPlayer;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Transmitter;
import java.util.ArrayList;
import java.util.List;

public final class MidiDeviceManager {
	private MidiDevice.Info selectedDeviceInfo;
	private MidiDevice activeDevice;
	private Transmitter activeTransmitter;
	private String lastError = "No MIDI input device detected.";

	public List<MidiDevice.Info> getInputDevices() {
		List<MidiDevice.Info> devices = new ArrayList<>();
		for (MidiDevice.Info info : MidiSystem.getMidiDeviceInfo()) {
			try {
				MidiDevice device = MidiSystem.getMidiDevice(info);
				if (device.getMaxTransmitters() != 0) {
					devices.add(info);
				}
			} catch (MidiUnavailableException ignored) {
			}
		}
		return devices;
	}

	public List<String> getDeviceSummaries() {
		List<MidiDevice.Info> devices = getInputDevices();
		List<String> summaries = new ArrayList<>();
		for (int i = 0; i < devices.size(); i++) {
			MidiDevice.Info info = devices.get(i);
			String suffix = selectedDeviceInfo != null && selectedDeviceInfo.equals(info) ? " [selected]" : "";
			summaries.add("[" + i + "] " + describe(info) + suffix);
		}
		return summaries;
	}

	public List<String> getDeviceIndexSuggestions() {
		List<String> suggestions = new ArrayList<>();
		for (int i = 0; i < getInputDevices().size(); i++) {
			suggestions.add(Integer.toString(i));
		}
		return suggestions;
	}

	public boolean ensureSelectedDevice() {
		restoreSavedSelection();
		if (selectedDeviceInfo != null) {
			return true;
		}

		List<MidiDevice.Info> devices = getInputDevices();
		if (devices.isEmpty()) {
			lastError = "No MIDI input device detected.";
			return false;
		}

		selectedDeviceInfo = devices.get(0);
		saveSelectedDevice();
		lastError = "";
		return true;
	}

	public boolean selectDevice(int index) {
		List<MidiDevice.Info> devices = getInputDevices();
		if (index < 0 || index >= devices.size()) {
			lastError = "Invalid index. Use /lm device list to see available devices.";
			return false;
		}

		selectedDeviceInfo = devices.get(index);
		saveSelectedDevice();
		lastError = "";
		return true;
	}

	public boolean startListening(LiveSongPlayer liveSongPlayer) {
		stopListening();
		if (!ensureSelectedDevice()) {
			return false;
		}

		try {
			activeDevice = MidiSystem.getMidiDevice(selectedDeviceInfo);
			activeDevice.open();
			activeTransmitter = activeDevice.getTransmitter();
			activeTransmitter.setReceiver(new MidiInputHandler(liveSongPlayer));
			lastError = "";
			return true;
		} catch (MidiUnavailableException e) {
			stopListening();
			lastError = "Failed to open selected MIDI device: " + e.getMessage();
			return false;
		}
	}

	public void stopListening() {
		if (activeTransmitter != null) {
			activeTransmitter.close();
			activeTransmitter = null;
		}
		if (activeDevice != null) {
			activeDevice.close();
			activeDevice = null;
		}
	}

	public boolean isListening() {
		return activeDevice != null && activeDevice.isOpen();
	}

	public String getSelectedDeviceLabel() {
		if (selectedDeviceInfo == null) {
			return "none";
		}
		return describe(selectedDeviceInfo);
	}

	public String getLastError() {
		return lastError;
	}

	private String describe(MidiDevice.Info info) {
		StringBuilder builder = new StringBuilder();
		builder.append(info.getName());
		if (!info.getVendor().isBlank()) {
			builder.append(" - ").append(info.getVendor());
		}
		if (!info.getDescription().isBlank()) {
			builder.append(" (").append(info.getDescription()).append(")");
		}
		return builder.toString();
	}

	private void restoreSavedSelection() {
		if (selectedDeviceInfo != null) {
			return;
		}

		String saved = Config.getConfig().selectedMidiDevice;
		if (saved == null || saved.isBlank()) {
			return;
		}

		for (MidiDevice.Info info : getInputDevices()) {
			if (saved.equals(buildPersistentId(info))) {
				selectedDeviceInfo = info;
				return;
			}
		}
	}

	private void saveSelectedDevice() {
		if (selectedDeviceInfo == null) {
			return;
		}

		Config.getConfig().selectedMidiDevice = buildPersistentId(selectedDeviceInfo);
		Config.saveConfigWithErrorHandling();
	}

	private String buildPersistentId(MidiDevice.Info info) {
		return info.getName() + "|" + info.getVendor() + "|" + info.getDescription();
	}
}
