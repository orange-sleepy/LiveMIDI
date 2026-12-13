# LiveMIDI

**Play your MIDI keyboard live in Minecraft with noteblocks, and play MIDI and NoteBlockStudio songs.**

LiveMIDI is a client-side Fabric mod for Minecraft. Plug in a MIDI keyboard or synth and everything you play comes out of noteblocks in game, so other players hear it too. It builds the noteblock stage around you by itself.

## Features

- **Live MIDI input**: play any MIDI keyboard, synth or drum pad in real time, with any General MIDI instrument, transpose, keyboard split, sustain pedal, metronome and recording to a MIDI file
- **Song playback**: play `.mid` and `.nbs` files from your `songs` folder, with search, favorites, history and random play (26.3 and newer)
- **Good sounding songs**: sustained long notes, no missing notes, a smart limit on simultaneous sounds and copper trumpets for brass (26.3 and newer)
- **Auto stage building** in `default`, `wide` or `spherical` shapes
- **Fake player**, rotation and swing animation, flying through the stage
- **Settings** with `$settings` or in Mod Menu, and a packet limit for strict servers

## Versions

- [26.3](https://github.com/orange-sleepy/LiveMIDI/tree/26.3) (2.0.0)
- [1.21.10](https://github.com/orange-sleepy/LiveMIDI/tree/1.21.10) (1.0.0)

## Requirements & Installation

See the README in the branch corresponding to your Minecraft version.

## Building from Source

```bash
git clone https://github.com/orange-sleepy/LiveMIDI.git
cd LiveMIDI
./gradlew build
```

The compiled JAR will be in `build/libs/`.

## Credits

- **Orangeness** — Creator & Maintainer
- **Harry Zhou** ([hhhzzzsss](https://github.com/hhhzzzsss)) — Original [SongPlayer](https://github.com/hhhzzzsss/SongPlayer) project, which this mod is based on

## License

This project is licensed under the [MIT License](LICENSE).

LiveMIDI is based on SongPlayer by Harry Zhou, also licensed under MIT.
