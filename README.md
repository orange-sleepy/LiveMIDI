# LiveMIDI

**Play your MIDI keyboard live in Minecraft with noteblocks, and play MIDI and NoteBlockStudio songs.**

LiveMIDI is a client-side mod for Fabric and NeoForge. Plug in a MIDI keyboard or synth and everything you play comes out of noteblocks in game, so other players hear it too. It builds the noteblock stage around you by itself.

## Features

- **Live MIDI input**: play any MIDI keyboard, synth or drum pad in real time, with any General MIDI instrument, transpose, keyboard split, sustain pedal, metronome and recording to a MIDI file
- **Song playback**: play `.mid` and `.nbs` files from your `songs` folder, with search, favorites, history and random play (2.0.0)
- **Good sounding songs**: sustained long notes, no missing notes, a smart limit on simultaneous sounds, and copper trumpets for brass on 26.x (2.0.0)
- **Auto stage building** in `default`, `wide` or `spherical` shapes
- **Fake player**, rotation and swing animation, flying through the stage
- **Settings** with `$settings`, in Mod Menu (Fabric) or the mod list (NeoForge), and a packet limit for strict servers

## Versions

| Minecraft | LiveMIDI | Fabric | NeoForge | Source |
|---|---|---|---|---|
| 26.3 | 2.0.0 | [livemidi-fabric-26.3.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B26.3) | [livemidi-neoforge-26.3.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B26.3) | [26.3 branch](https://github.com/orange-sleepy/LiveMIDI/tree/26.3) |
| 26.2 | 2.0.0 | [livemidi-fabric-26.2.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B26.2) | [livemidi-neoforge-26.2.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B26.2) | [26.2 branch](https://github.com/orange-sleepy/LiveMIDI/tree/26.2) |
| 26.1 | 2.0.0 | [livemidi-fabric-26.1.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B26.1) | [livemidi-neoforge-26.1.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B26.1) | [26.1 branch](https://github.com/orange-sleepy/LiveMIDI/tree/26.1) |
| 1.21.11 | 2.0.0 | [livemidi-fabric-1.21.11.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B1.21.11) | [livemidi-neoforge-1.21.11.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B1.21.11) | [1.21.11 branch](https://github.com/orange-sleepy/LiveMIDI/tree/1.21.11) |
| 1.21.10 | 2.0.0 | [livemidi-fabric-1.21.10.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B1.21.10) | [livemidi-neoforge-1.21.10.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.0.0%2B1.21.10) | [1.21.10 branch](https://github.com/orange-sleepy/LiveMIDI/tree/1.21.10) |
| 1.21.10 | 1.0.0 | [livemidi-1.21.10.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/1.21.10) | | [1.0.0 source](https://github.com/orange-sleepy/LiveMIDI/tree/928a081) |

Version 2.0.0 also plays songs and adds all the sound quality features. Version 1.0.0 only plays live MIDI input.

## Installation

**Fabric**: install [Fabric Loader](https://fabricmc.net/use/), then put [Fabric API](https://modrinth.com/mod/fabric-api) and `livemidi-fabric-<version>.jar` in your `mods` folder. [Mod Menu](https://modrinth.com/mod/modmenu) is optional, for the settings screen.

**NeoForge**: install [NeoForge](https://neoforged.net/), then put `livemidi-neoforge-<version>.jar` in your `mods` folder. The settings are behind the Config button of the mod list.

You can also get LiveMIDI on [Modrinth](https://modrinth.com/mod/livemidi).

## Quick start

1. Plug in your MIDI keyboard or synth.
2. Stand in an open area and type `$liveMidi` in the chat. LiveMIDI builds the noteblocks around you, then you can play.
3. `$liveMidi violin` switches instrument, `$stop` stops.

To play songs, put `.mid` or `.nbs` files in the `songs` folder of your Minecraft directory and use `$play <song name>`. `$help` lists every command. Each version's branch has the full documentation.

## Building from source

Each Minecraft version has its own branch:

```bash
git clone -b 26.3 https://github.com/orange-sleepy/LiveMIDI.git
cd LiveMIDI
./gradlew build               # Fabric jar in build/libs/
./gradlew -p neoforge build   # NeoForge jar in neoforge/build/libs/
```

Versions 26.x need a Java 25 JDK, 1.21.x need Java 21.

## Credits

- **Orangeness**: creator and maintainer
- **Harry Zhou** ([hhhzzzsss](https://github.com/hhhzzzsss)) and the contributors of [SongPlayer](https://github.com/hhhzzzsss/SongPlayer): the original mod LiveMIDI is based on
- **[AidenRTRRgfdm](https://github.com/AidenRTRRgfdm/SongPlayer)** and **[jbm11208](https://github.com/jbm11208/SongPlayer)**: fixes and features from their SongPlayer forks, used in 2.0.0
- **Sk8kman and Lizard16**: the spherical stage design

## License

LiveMIDI is licensed under the [MIT License](https://github.com/orange-sleepy/LiveMIDI/blob/26.3/LICENSE). It is based on SongPlayer by Harry Zhou, also under MIT.
