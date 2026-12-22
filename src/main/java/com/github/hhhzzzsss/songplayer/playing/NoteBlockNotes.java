package com.github.hhhzzzsss.songplayer.playing;

import com.github.hhhzzzsss.songplayer.song.Instrument;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

import java.util.EnumMap;

/** Converts block properties to SongPlayer's stable note IDs with O(1) lookup and zero allocations. */
public final class NoteBlockNotes {
    private static final EnumMap<NoteBlockInstrument, Integer> BASE_ID = new EnumMap<>(NoteBlockInstrument.class);

    static {
        Instrument[] instruments = Instrument.values();
        for (NoteBlockInstrument nbi : NoteBlockInstrument.values()) {
            String name = nbi.getSerializedName();
            for (Instrument instrument : instruments) {
                if (instrument.name().equalsIgnoreCase(name)) {
                    BASE_ID.put(nbi, instrument.instrumentId * 25);
                    break;
                }
            }
        }
    }

    private NoteBlockNotes() {}

    public static int getNoteId(BlockState state) {
        if (!state.is(Blocks.NOTE_BLOCK)) return -1;
        Integer base = BASE_ID.get(state.getValue(NoteBlock.INSTRUMENT));
        if (base == null) return -1;
        return base + state.getValue(NoteBlock.NOTE);
    }
}
