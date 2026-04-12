package xyz.orangeness.livemidi.client.midi;

public record LiveMidiNoteEvent(int channel, int program, int pitch, int velocity, long timestamp) {
}
