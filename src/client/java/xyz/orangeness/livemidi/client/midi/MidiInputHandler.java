package xyz.orangeness.livemidi.client.midi;

import xyz.orangeness.livemidi.client.playing.LiveSongPlayer;

import javax.sound.midi.MidiMessage;
import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;
import java.util.Arrays;

public final class MidiInputHandler implements Receiver {
	private final LiveSongPlayer liveSongPlayer;
	private final int[] channelPrograms = new int[16];

	public MidiInputHandler(LiveSongPlayer liveSongPlayer) {
		this.liveSongPlayer = liveSongPlayer;
		Arrays.fill(channelPrograms, 0);
	}

	@Override
	public void send(MidiMessage message, long timeStamp) {
		if (!(message instanceof ShortMessage shortMessage)) {
			return;
		}

		int command = shortMessage.getCommand();
		int channel = shortMessage.getChannel();
		if (command == ShortMessage.PROGRAM_CHANGE) {
			channelPrograms[channel] = shortMessage.getData1();
			return;
		}

		if (command == ShortMessage.NOTE_ON) {
			int velocity = shortMessage.getData2();
			if (velocity <= 0) {
				return;
			}

			liveSongPlayer.queueNote(new LiveMidiNoteEvent(
					channel,
					channelPrograms[channel],
					shortMessage.getData1(),
					velocity,
					timeStamp));
		}
	}

	@Override
	public void close() {
	}
}
