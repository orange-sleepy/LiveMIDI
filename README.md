<p align="center"><img src="icon.png" alt="LiveMIDI icon" width="160"></p>

<h1 align="center">LiveMIDI</h1>

**Play your MIDI keyboard live in Minecraft with noteblocks, and play MIDI and NoteBlockStudio songs.**

LiveMIDI is a client-side mod for Fabric, NeoForge and Forge. Plug in a MIDI keyboard or synth and everything you play comes out of noteblocks in game, so other players hear it too. It builds the noteblock stage around you by itself.

## Features

- **Live MIDI input**: play any MIDI keyboard, synth or drum pad in real time, with any General MIDI instrument, transpose, keyboard split, sustain pedal, metronome and recording to a MIDI file
- **Song playback**: play `.mid` and `.nbs` files from your `songs` folder, with search, favorites, history and random play (2.0.0)
- **Good sounding songs**: sustained long notes, no missing notes, a smart limit on simultaneous sounds, and copper trumpets for brass on 26.x (2.0.0)
- **Auto stage building** in `default`, `wide` or `spherical` shapes
- **Fake player**, rotation and swing animation, flying through the stage
- **Settings** with `$settings`, in Mod Menu (Fabric) or the mod list (NeoForge/Forge), and a packet limit for strict servers
- **No NBT build** for servers that don't allow items with NBT: the stage is built with normal blocks and each noteblock is tuned by clicking it, with a bigger stage when the server gives more reach (2.1.0)
- **Head movement** setting: the server doesn't see you turn your head while a song plays (2.1.0)
- **Pause/resume & Bossbar**: `$pause` (toggles pause/resume), `$resume`, and an optional bossbar progress display instead of the action bar (2.2.0)

## Versions

| Minecraft | LiveMIDI | Fabric | NeoForge / Forge | Source |
|---|---|---|---|---|
| 26.3 | 2.2.0 | [livemidi-fabric-26.3.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B26.3) | [livemidi-neoforge-26.3.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B26.3) | [26.3 branch](https://github.com/orange-sleepy/LiveMIDI/tree/26.3) |
| 26.2 | 2.2.0 | [livemidi-fabric-26.2.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B26.2) | [livemidi-neoforge-26.2.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B26.2) | [26.2 branch](https://github.com/orange-sleepy/LiveMIDI/tree/26.2) |
| 26.1 | 2.2.0 | [livemidi-fabric-26.1.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B26.1) | [livemidi-neoforge-26.1.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B26.1) | [26.1 branch](https://github.com/orange-sleepy/LiveMIDI/tree/26.1) |
| 1.21.11 | 2.2.0 | [livemidi-fabric-1.21.11.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.21.11) | [livemidi-neoforge-1.21.11.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.21.11) | [1.21.11 branch](https://github.com/orange-sleepy/LiveMIDI/tree/1.21.11) |
| 1.21.10 | 2.2.0 | [livemidi-fabric-1.21.10.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.21.10) | [livemidi-neoforge-1.21.10.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.21.10) | [1.21.10 branch](https://github.com/orange-sleepy/LiveMIDI/tree/1.21.10) |
| 1.21.1 | 2.2.0 | [livemidi-fabric-1.21.1.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.21.1) | [livemidi-neoforge-1.21.1.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.21.1) | [1.21.1 branch](https://github.com/orange-sleepy/LiveMIDI/tree/1.21.1) |
| 1.20.1 | 2.2.0 | [livemidi-fabric-1.20.1.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.20.1) | [livemidi-forge-1.20.1.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.20.1) | [1.20.1 branch](https://github.com/orange-sleepy/LiveMIDI/tree/1.20.1) |
| 1.19.2 | 2.2.0 | [livemidi-fabric-1.19.2.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.19.2) | [livemidi-forge-1.19.2.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.19.2) | [1.19.2 branch](https://github.com/orange-sleepy/LiveMIDI/tree/1.19.2) |
| 1.18.2 | 2.2.0 | [livemidi-fabric-1.18.2.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.18.2) | [livemidi-forge-1.18.2.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/2.2.0%2B1.18.2) | [1.18.2 branch](https://github.com/orange-sleepy/LiveMIDI/tree/1.18.2) |
| 1.21.10 | 1.0.0 | [livemidi-1.21.10.jar](https://github.com/orange-sleepy/LiveMIDI/releases/tag/1.21.10) | | [1.0.0 source](https://github.com/orange-sleepy/LiveMIDI/tree/928a081) |

Version 2.0 also plays songs and adds all the sound quality features. Version 1.0.0 only plays live MIDI input.

## Installation

**Fabric**: install [Fabric Loader](https://fabricmc.net/use/), then put [Fabric API](https://modrinth.com/mod/fabric-api) and `livemidi-fabric-<version>.jar` in your `mods` folder. [Mod Menu](https://modrinth.com/mod/modmenu) is optional, for the settings screen.

**NeoForge**: install [NeoForge](https://neoforged.net/), then put `livemidi-neoforge-<version>.jar` in your `mods` folder. The settings are behind the Config button of the mod list.

**Forge** (1.20.1, 1.19.2, 1.18.2): install [Forge](https://files.minecraftforge.net/), then put the `livemidi-forge` jar for your version in your `mods` folder. The 1.20.1 jar also works on NeoForge 1.20.1.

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

Versions 26.x need a Java 25 JDK, 1.21.x need Java 21 and 1.20.1, 1.19.2 and 1.18.2 need Java 17. On those three the second build is `./gradlew -p forge build`.

## Credits

- **Orangeness**: creator and maintainer
- **Harry Zhou** ([hhhzzzsss](https://github.com/hhhzzzsss)) and the contributors of [SongPlayer](https://github.com/hhhzzzsss/SongPlayer): the original mod LiveMIDI is based on
- **[AidenRTRRgfdm](https://github.com/AidenRTRRgfdm/SongPlayer)** and **[jbm11208](https://github.com/jbm11208/SongPlayer)**: fixes and features from their SongPlayer forks, used in 2.0.0
- **Sk8kman and Lizard16**: the spherical stage design

## License

LiveMIDI is licensed under the [MIT License](https://github.com/orange-sleepy/LiveMIDI/blob/26.3/LICENSE). It is based on SongPlayer by Harry Zhou, also under MIT.
