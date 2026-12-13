package com.github.hhhzzzsss.songplayer.playing;

import com.github.hhhzzzsss.songplayer.song.Instrument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blocks for the no-NBT build mode: a noteblock gets its instrument from the block under it,
 * so the stage is built with plain items (no block state data) and each noteblock is tuned by clicking it.
 * Everything that changes between Minecraft versions is in this class.
 */
public final class NoNbtBlocks {
    /** Instruments that exist in this Minecraft version (no copper trumpets before 26.1). */
    public static final int INSTRUMENT_COUNT = 16;

    /** Preferred block under the noteblock for each instrument, by Instrument id. */
    private static final String[] PREFERRED = {
            "dirt", "stone", "sand", "glass", "oak_planks", "clay", "gold_block", "white_wool",
            "packed_ice", "bone_block", "iron_block", "soul_sand", "pumpkin", "emerald_block", "hay_block", "glowstone",
            // Waxed copper never oxidizes, so the trumpet never changes
            "waxed_copper_block", "waxed_exposed_copper", "waxed_oxidized_copper", "waxed_weathered_copper",
    };

    private static Block[] bases;

    private NoNbtBlocks() {}

    /** The instrument a noteblock placed on this block plays, as an Instrument id, or -1. */
    public static int instrumentId(BlockState state) {
        // Wool gives the guitar through a block tag, which only exists once a world is loaded: use its material instead
        if (state.getMaterial() == net.minecraft.world.level.material.Material.WOOL) return Instrument.GUITAR.instrumentId;
        String name = NoteBlockInstrument.byState(state).getSerializedName();
        for (Instrument instrument : Instrument.values()) {
            if (instrument.name().equalsIgnoreCase(name)) return instrument.instrumentId;
        }
        return -1;
    }

    /** The block to put under a noteblock so that it plays this instrument, or null if there is none. */
    public static synchronized Block baseFor(int instrumentId) {
        if (bases == null) {
            bases = new Block[INSTRUMENT_COUNT];
            for (int id = 0; id < INSTRUMENT_COUNT; id++) bases[id] = findBase(id);
        }
        if (instrumentId >= 0 && instrumentId < INSTRUMENT_COUNT && bases[instrumentId] == null) bases[instrumentId] = findBase(instrumentId);
        return instrumentId >= 0 && instrumentId < INSTRUMENT_COUNT ? bases[instrumentId] : null;
    }

    /**
     * How far from your eyes (to a block's center) the stage can go. The server accepts block clicks up to
     * the player's block interaction range + 1, and that range is 0.5 shorter in survival, where songs play.
     * Vanilla gives 6, like the classic stages.
     */
    public static double stageReach() {
        // No reach attribute before 1.20.5: everyone has the vanilla reach
        return 6.0;
    }

    /** False under the bottom or over the top of the world, where nothing can be placed. */
    public static boolean insideWorld(BlockPos pos) {
        return !com.github.hhhzzzsss.songplayer.SongPlayer.MC.level.isOutsideBuildHeight(pos);
    }

    /** Sand and gravel fall when there is nothing under them. */
    public static boolean falls(Block block) {
        return block instanceof FallingBlock;
    }

    private static Block findBase(int instrumentId) {
        Block fallback = null;
        for (Block block : Registry.BLOCK) {
            BlockState state = block.defaultBlockState();
            if (instrumentId(state) != instrumentId || block.asItem() == Items.AIR) continue;
            if (Registry.BLOCK.getKey(block).getPath().equals(PREFERRED[instrumentId])) return block;
            // Otherwise any plain full block with an item that plays this instrument
            if (fallback == null && !state.hasBlockEntity() && !state.isAir()
                    && state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                    ) {
                fallback = block;
            }
        }
        return fallback;
    }
}
