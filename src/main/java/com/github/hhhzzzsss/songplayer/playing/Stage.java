package com.github.hhhzzzsss.songplayer.playing;

import com.github.hhhzzzsss.songplayer.Config;
import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.github.hhhzzzsss.songplayer.Util;
import com.github.hhhzzzsss.songplayer.song.Instrument;
import com.github.hhhzzzsss.songplayer.song.Song;
import java.util.*;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class Stage {
	private final Minecraft MC = SongPlayer.MC;

	public enum StageType {
		DEFAULT,
		WIDE,
		SPHERICAL,
	}

	public String worldName;
	public String serverIdentifier;
	public BlockPos position;
	public HashMap<Integer, BlockPos> noteblockPositions = new HashMap<>();
	public HashSet<BlockPos> noteblockPosSet = new HashSet<>();

	// Not used in survival-only mode
	public LinkedList<BlockPos> requiredBreaks = new LinkedList<>();
	public TreeSet<Integer> missingNotes = new TreeSet<>();
	public int totalMissingNotes = 0;
	private static String lastStageWarning = null;

	// Only used in survival-only mode
	public LinkedList<BlockPos> requiredClicks = new LinkedList<>();

	// Only used in no-NBT mode: the steps to build the stage with plain items, in order
	public enum BuildActionType { BREAK, PLACE, CLICK }
	public record BuildAction(BuildActionType type, BlockPos pos, net.minecraft.world.level.block.Block block) {}
	public LinkedList<BuildAction> buildActions = new LinkedList<>();
	public int totalBuildActions = 0;
	// Reach used to lay out the stage: 6 for the classic stages, the player's real reach for the no-NBT stage
	private double reach = 6.0;
	// A noteblock spot of the no-NBT stage, with the block under it that sets its instrument
	private record NoNbtSlot(BlockPos note, BlockPos base, boolean snareOk) {}

	public Stage() {
		position = MC.player.blockPosition();

		// Information tracked for checking cleanup conditions
		worldName = Util.getWorldName();
		serverIdentifier = Util.getServerIdentifier();
		System.out.println("Server identifier: " + serverIdentifier);
	}

	public void movePlayerToStagePosition() {
		MC.player.moveTo(position.getX() + 0.5, position.getY() + 0.0, position.getZ() + 0.5, MC.player.getYRot(), MC.player.getXRot());
		MC.player.setDeltaMovement(Vec3.ZERO);
		sendMovementPacketToStagePosition();
	}

	public void sendMovementPacketToStagePosition() {
		boolean look = Config.getConfig().headMovement || Config.getConfig().rotate;
		// NaN keeps the look the server already has
		StageMovementPackets.sendStageMovement(MC.getConnection().getConnection(), position,
				look ? MC.player.getYRot() : Float.NaN, look ? MC.player.getXRot() : Float.NaN);
	}

	public static boolean usesNoNbtBuild() {
		return Config.getConfig().noNbt && !Config.getConfig().survivalOnly;
	}

	public void checkBuildStatus(Song song) {
		if (usesNoNbtBuild()) {
			checkNoNbtBuildStatus(song);
			return;
		}
		buildActions.clear();
		reach = 6.0;
		noteblockPositions.clear();
		noteblockPosSet.clear();
		missingNotes.clear();

		// Add all required notes to missingNotes
		for (int i=0; i<500; i++) {
			if (song.requiredNotes[i]) {
				missingNotes.add(i);
			}
		}

		ArrayList<BlockPos> noteblockLocations = new ArrayList<>();
		HashSet<BlockPos> breakLocations = new HashSet<>();
		switch (Config.getConfig().stageType) {
			case DEFAULT -> loadDefaultBlocks(noteblockLocations, breakLocations);
			case WIDE -> loadWideBlocks(noteblockLocations, breakLocations);
			case SPHERICAL -> loadSphericalBlocks(noteblockLocations, breakLocations);
		}

		// Sorting noteblock and break locations
		noteblockLocations.sort((a, b) -> {
			// First sort by y
			int a_dy = a.getY() - position.getY();
			int b_dy = b.getY() - position.getY();
			if (a_dy == -1) a_dy = 0; // same layer
			if (b_dy == -1) b_dy = 0; // same layer
			if (Math.abs(a_dy) < Math.abs(b_dy)) {
				return -1;
			} else if (Math.abs(a_dy) > Math.abs(b_dy)) {
				return 1;
			}
			// Then sort by horizontal distance
			int a_dx = a.getX() - position.getX();
			int a_dz = a.getZ() - position.getZ();
			int b_dx = b.getX() - position.getX();
			int b_dz = b.getZ() - position.getZ();
			int a_dist = a_dx*a_dx + a_dz*a_dz;
			int b_dist = b_dx*b_dx + b_dz*b_dz;
			if (a_dist < b_dist) {
				return -1;
			} else if (a_dist > b_dist) {
				return 1;
			}
			// Finally sort by angle
			double a_angle = Math.atan2(a_dz, a_dx);
			double b_angle = Math.atan2(b_dz, b_dx);
			if (a_angle < b_angle) {
				return -1;
			} else if (a_angle > b_angle) {
				return 1;
			} else {
				return 0;
			}
		});

		// Remove already-existing notes from missingNotes, adding their positions to noteblockPositions, and create a list of unused noteblock locations
		ArrayList<BlockPos> unusedNoteblockLocations = new ArrayList<>();
		for (BlockPos nbPos : noteblockLocations) {
			BlockState bs = SongPlayer.MC.level.getBlockState(nbPos);
			int noteId = NoteBlockNotes.getNoteId(bs);
			if (noteId >= 0) {
				if (missingNotes.contains(noteId)) {
					missingNotes.remove(noteId);
					noteblockPositions.put(noteId, nbPos);

					noteblockPosSet.add(nbPos);
				}
				else {
					unusedNoteblockLocations.add(nbPos);
				}
			}
			else {
				unusedNoteblockLocations.add(nbPos);
			}
		}

		// Cull noteblocks that won't fit in stage: drop the least used ones, and say so instead of losing notes silently
		if (missingNotes.size() > unusedNoteblockLocations.size()) {
			int[] usage = new int[500];
			for (com.github.hhhzzzsss.songplayer.song.Note n : song.notes) usage[n.noteId]++;
			int culledBlocks = 0;
			int culledNotes = 0;
			while (missingNotes.size() > unusedNoteblockLocations.size()) {
				int leastUsed = -1;
				for (int id : missingNotes) {
					if (leastUsed < 0 || usage[id] < usage[leastUsed]) leastUsed = id;
				}
				missingNotes.remove(leastUsed);
				culledBlocks++;
				culledNotes += usage[leastUsed];
			}
			String warning = "§cThe stage is too small for this song: " + culledBlocks + " noteblocks don't fit, so "
					+ culledNotes + " notes won't play. Try a bigger stage with §4setStageType WIDE§c or §4SPHERICAL§c.";
			if (!warning.equals(lastStageWarning)) {
				lastStageWarning = warning;
				Util.showChatMessage(warning);
			}
		}

		// Populate missing noteblocks into the unused noteblock locations
		int idx = 0;
		for (int noteId : missingNotes) {
			BlockPos bp = unusedNoteblockLocations.get(idx++);
			noteblockPositions.put(noteId, bp);

			noteblockPosSet.add(bp);
		}

		for (BlockPos bp : noteblockPositions.values()) { // Optional break locations
			breakLocations.add(bp.above());
		}

		requiredBreaks = breakLocations
				.stream()
				.filter((bp) -> {
					BlockState bs = SongPlayer.MC.level.getBlockState(bp);
					return !bs.isAir() && !bs.getMaterial().isLiquid();
				})
				.sorted((a, b) -> {
					// First sort by y
					if (a.getY() < b.getY()) {
						return -1;
					} else if (a.getY() > b.getY()) {
						return 1;
					}
					// Then sort by horizontal distance
					int a_dx = a.getX() - position.getX();
					int a_dz = a.getZ() - position.getZ();
					int b_dx = b.getX() - position.getX();
					int b_dz = b.getZ() - position.getZ();
					int a_dist = a_dx*a_dx + a_dz*a_dz;
					int b_dist = b_dx*b_dx + b_dz*b_dz;
					if (a_dist < b_dist) {
						return -1;
					} else if (a_dist > b_dist) {
						return 1;
					}
					// Finally sort by angle
					double a_angle = Math.atan2(a_dz, a_dx);
					double b_angle = Math.atan2(b_dz, b_dx);
					if (a_angle < b_angle) {
						return -1;
					} else if (a_angle > b_angle) {
						return 1;
					} else {
						return 0;
					}
				})
				.collect(Collectors.toCollection(LinkedList::new));

		if (requiredBreaks.stream().allMatch(bp -> !withinBreakingDist(bp.getX()-position.getX(), bp.getY()-position.getY(), bp.getZ()-position.getZ()))) {
			requiredBreaks.clear();
		}

		// Set total missing notes
		totalMissingNotes = missingNotes.size();
	}

	public void checkSurvivalBuildStatus(Song song) throws NotEnoughInstrumentsException {
		noteblockPositions.clear();
		noteblockPosSet.clear();

		Map<BlockPos, Integer>[] instrumentMap = loadSurvivalBlocks();

		int[] requiredInstruments = new int[20];
		boolean hasMissing = false;
		for (int instrumentId = 0; instrumentId < 20; instrumentId++) {
			for (int pitch = 0; pitch < 25; pitch++) {
				int noteId = instrumentId*25 + pitch;
				if (song.requiredNotes[noteId]) {
					requiredInstruments[instrumentId]++;
				}
			}
			if (requiredInstruments[instrumentId] > instrumentMap[instrumentId].size()) {
				hasMissing = true;
			}
		}

		if (hasMissing) {
			int[] foundInstruments = new int[20];
			for (int i = 0; i < 20; i++) {
				foundInstruments[i] = instrumentMap[i].size();
			}
			throw new NotEnoughInstrumentsException(requiredInstruments, foundInstruments);
		}

		for (int noteid=0; noteid<500; noteid++) {
			if (song.requiredNotes[noteid]) {
				int instrumentId = noteid / 25;
				int targetPitch = noteid % 25;
				Map.Entry<BlockPos, Integer> closest = instrumentMap[instrumentId].entrySet()
						.stream()
						.min((a, b) -> {
							int adist = (targetPitch - a.getValue() + 25) % 25;
							int bdist = (targetPitch - b.getValue() + 25) % 25;
							return Integer.compare(adist, bdist);
						})
						.get();
				BlockPos bp = closest.getKey();
				int closestPitch = closest.getValue();
				instrumentMap[instrumentId].remove(bp);
				noteblockPositions.put(noteid, bp);

				noteblockPosSet.add(bp);
				int repetitions = (targetPitch - closestPitch + 25) % 25;
				for (int i = 0; i < repetitions; i++) {
					requiredClicks.add(bp);
				}
			}
		}
	}

	public class NotEnoughInstrumentsException extends Exception {
		public int[] requiredInstruments;
		public int[] foundInstruments;
		public NotEnoughInstrumentsException(int[] requiredInstruments, int[] foundInstruments) {
			this.requiredInstruments = requiredInstruments;
			this.foundInstruments = foundInstruments;
		}
		public void giveInstrumentSummary() {
			Util.showChatMessage("§c------------------------------");
			Util.showChatMessage("§cMissing instruments required to play song:");
			for (int instrumentId = 0; instrumentId < 20; instrumentId++) {
				if (requiredInstruments[instrumentId] > 0) {
					Instrument instrument = Instrument.getInstrumentFromId(instrumentId);
					Util.showChatMessage(String.format(
							"    §3%s (%s): §%s%d/%d",
							instrument.name(), instrument.material,
							foundInstruments[instrumentId] < requiredInstruments[instrumentId] ? "c" : "a",
							foundInstruments[instrumentId], requiredInstruments[instrumentId]
					));
				}
			}
			Util.showChatMessage("§c------------------------------");
		}
	}

	/**
	 * No-NBT stage: every noteblock sits on the block that gives its instrument and has air above it,
	 * so the floors are 3 blocks apart:
	 * below you, instrument blocks at y-2, noteblocks at y-1, air at y+0 (where you stand), then y-5/y-4/y-3 and so on;
	 * above you, instrument blocks at y+1, noteblocks at y+2, air at y+3 (nothing right above your head), then y+4/y+5/y+6.
	 * How many floors and how wide they are depends on your reach.
	 * Snare blocks (sand, gravel) fall, so they only go where a support block can be placed under them.
	 */
	/**
	 * Uses no more reach than the song needs: start from the normal reach (6) and grow until every note fits,
	 * up to the player's reach. Capped at 16, which already holds every possible note many times over
	 * (a huge reach would otherwise mean millions of spots to compute).
	 */
	private List<NoNbtSlot> loadNoNbtSlots(int needed) {
		double maxReach = Math.min(16.0, Math.max(1.0, NoNbtBlocks.stageReach()));
		double r = Math.min(6.0, maxReach);
		while (true) {
			List<NoNbtSlot> slots = loadNoNbtSlots(r);
			if (slots.size() >= needed || r >= maxReach) return slots;
			r = Math.min(maxReach, r + 0.5);
		}
	}

	private List<NoNbtSlot> loadNoNbtSlots(double stageReach) {
		reach = stageReach;
		int radius = (int) Math.ceil(reach);
		List<int[]> spots = new ArrayList<>(); // dx, noteY, dz, baseY
		Set<BlockPos> airNeeded = new HashSet<>();
		Set<BlockPos> used = new HashSet<>();
		airNeeded.add(position);
		airNeeded.add(position.above());
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				// Floors below: noteblock at -1, -4, -7...
				for (int k = 0; ; k++) {
					int noteY = -1 - 3 * k;
					if (!withinBreakingDist(dx, noteY, dz)) break;
					if (!withinBreakingDist(dx, noteY - 1, dz)) break;
					spots.add(new int[]{dx, noteY, dz, noteY - 1});
				}
				// Floors above: noteblock at +2, +5, +8... (not on top of your head)
				for (int k = 0; ; k++) {
					int noteY = 2 + 3 * k;
					if (!withinBreakingDist(dx, noteY - 1, dz) || !withinBreakingDist(dx, noteY, dz) || !withinBreakingDist(dx, noteY + 1, dz)) break;
					if (k == 0 && dx == 0 && dz == 0) continue;
					spots.add(new int[]{dx, noteY, dz, noteY - 1});
				}
			}
		}
		// Nothing can be built under the bottom or over the top of the world
		spots.removeIf(spot -> !NoNbtBlocks.insideWorld(position.offset(spot[0], spot[1] + 1, spot[2]))
				|| !NoNbtBlocks.insideWorld(position.offset(spot[0], spot[3], spot[2])));
		for (int[] spot : spots) {
			BlockPos note = position.offset(spot[0], spot[1], spot[2]);
			airNeeded.add(note.above());
			used.add(note);
			used.add(position.offset(spot[0], spot[3], spot[2]));
		}
		List<NoNbtSlot> slots = new ArrayList<>();
		for (int[] spot : spots) {
			BlockPos note = position.offset(spot[0], spot[1], spot[2]);
			BlockPos base = position.offset(spot[0], spot[3], spot[2]);
			BlockPos support = base.below();
			boolean snareOk = withinBreakingDist(spot[0], spot[3] - 1, spot[2]) && !airNeeded.contains(support) && !used.contains(support)
					&& NoNbtBlocks.insideWorld(support);
			slots.add(new NoNbtSlot(note, base, snareOk));
		}
		// Closest to your eyes first
		slots.sort(Comparator.comparingDouble(slot -> {
			double dx = slot.note().getX() + 0.5 - (position.getX() + 0.5);
			double dy = slot.note().getY() + 0.5 - (position.getY() + 1.62);
			double dz = slot.note().getZ() + 0.5 - (position.getZ() + 0.5);
			return dx * dx + dy * dy + dz * dz;
		}));
		return slots;
	}

	public void checkNoNbtBuildStatus(Song song) {
		noteblockPositions.clear();
		noteblockPosSet.clear();
		missingNotes.clear();
		requiredBreaks.clear();
		buildActions.clear();
		var level = SongPlayer.MC.level;

		int[] usage = new int[500];
		for (com.github.hhhzzzsss.songplayer.song.Note n : song.notes) usage[n.noteId]++;
		List<Integer> notes = new ArrayList<>();
		for (int i = 0; i < 500; i++) {
			if (song.requiredNotes[i] && NoNbtBlocks.baseFor(i / 25) != null) notes.add(i);
		}

		List<NoNbtSlot> slots = loadNoNbtSlots(notes.size());
		LinkedHashMap<BlockPos, NoNbtSlot> free = new LinkedHashMap<>();
		for (NoNbtSlot slot : slots) free.put(slot.note(), slot);
		Map<Integer, NoNbtSlot> assigned = new HashMap<>();

		// 1. Keep the noteblocks that are already right, so checking again doesn't move anything
		for (NoNbtSlot slot : slots) {
			int id = NoteBlockNotes.getNoteId(level.getBlockState(slot.note()));
			if (id >= 0 && id < 500 && song.requiredNotes[id] && !assigned.containsKey(id) && (id / 25 != 2 || slot.snareOk())) {
				assigned.put(id, slot);
				free.remove(slot.note());
			}
		}

		// 2. Place the other notes, the most played ones first. Snare first, it only fits on some spots.
		List<Integer> remaining = new ArrayList<>();
		for (int id : notes) if (!assigned.containsKey(id)) remaining.add(id);
		remaining.sort(Comparator.<Integer>comparingInt(id -> id / 25 == 2 ? 0 : 1).thenComparingInt(id -> -usage[id]));
		int culledBlocks = 0;
		int culledNotes = 0;
		for (int id : remaining) {
			int instrument = id / 25;
			int pitch = id % 25;
			NoNbtSlot best = null;
			int bestClicks = Integer.MAX_VALUE;
			for (NoNbtSlot slot : free.values()) {
				if (instrument == 2 && !slot.snareOk()) continue;
				// A noteblock that already has this instrument only needs a few clicks
				int existing = NoteBlockNotes.getNoteId(level.getBlockState(slot.note()));
				if (existing >= 0 && existing / 25 == instrument) {
					int clicks = (pitch - existing % 25 + 25) % 25;
					if (clicks < bestClicks) {
						best = slot;
						bestClicks = clicks;
					}
				} else if (best == null) {
					best = slot; // closest free spot
				}
			}
			if (best == null) {
				culledBlocks++;
				culledNotes += usage[id];
				continue;
			}
			assigned.put(id, best);
			free.remove(best.note());
		}
		if (culledBlocks > 0) {
			String warning = "§cThe no-NBT stage is too small for this song: " + culledBlocks + " noteblocks don't fit, so "
					+ culledNotes + " notes won't play.";
			if (!warning.equals(lastStageWarning)) {
				lastStageWarning = warning;
				Util.showChatMessage(warning);
			}
		}

		// 3. Work out what has to change on each spot
		List<BuildAction> breaks = new ArrayList<>();
		List<BuildAction> supports = new ArrayList<>();
		List<BuildAction> bases = new ArrayList<>();
		List<BuildAction> noteblocks = new ArrayList<>();
		List<BuildAction> clicks = new ArrayList<>();
		Set<BlockPos> toBreak = new HashSet<>();
		// Room for you to stand
		toBreak.add(position);
		toBreak.add(position.above());

		for (Map.Entry<Integer, NoNbtSlot> entry : assigned.entrySet()) {
			int id = entry.getKey();
			int instrument = id / 25;
			int pitch = id % 25;
			NoNbtSlot slot = entry.getValue();
			noteblockPositions.put(id, slot.note());

			BlockState noteState = level.getBlockState(slot.note());
			int current = NoteBlockNotes.getNoteId(noteState);
			boolean isNoteblock = noteState.is(net.minecraft.world.level.block.Blocks.NOTE_BLOCK);
			boolean rightInstrument = current >= 0 && current / 25 == instrument;

			if (!rightInstrument) {
				BlockState baseState = level.getBlockState(slot.base());
				boolean baseOk = NoNbtBlocks.instrumentId(baseState) == instrument && !baseState.isAir();
				if (!baseOk) {
					net.minecraft.world.level.block.Block base = NoNbtBlocks.baseFor(instrument);
					if (!baseState.isAir() && !baseState.getMaterial().isLiquid()) toBreak.add(slot.base());
					if (NoNbtBlocks.falls(base)) {
						BlockState below = level.getBlockState(slot.base().below());
						if (below.isAir() || below.getMaterial().isLiquid() || below.getMaterial().isReplaceable()) {
							supports.add(new BuildAction(BuildActionType.PLACE, slot.base().below(), net.minecraft.world.level.block.Blocks.STONE));
						}
					}
					bases.add(new BuildAction(BuildActionType.PLACE, slot.base(), base));
				} else if (isNoteblock) {
					// The block under it is right but the noteblock didn't update: place it again
					toBreak.add(slot.note());
					isNoteblock = false;
				}
			}

			int currentPitch = 0;
			if (!isNoteblock) {
				if (!noteState.isAir() && !noteState.getMaterial().isLiquid()) toBreak.add(slot.note());
				noteblocks.add(new BuildAction(BuildActionType.PLACE, slot.note(), net.minecraft.world.level.block.Blocks.NOTE_BLOCK));
			} else {
				currentPitch = noteState.getValue(net.minecraft.world.level.block.NoteBlock.NOTE);
			}
			int clickCount = (pitch - currentPitch + 25) % 25;
			for (int i = 0; i < clickCount; i++) {
				clicks.add(new BuildAction(BuildActionType.CLICK, slot.note(), null));
			}

			BlockState above = level.getBlockState(slot.note().above());
			if (!above.isAir() && !above.getMaterial().isLiquid()) toBreak.add(slot.note().above());
		}

		for (BlockPos bp : toBreak) {
			BlockState bs = level.getBlockState(bp);
			if (!bs.isAir() && !bs.getMaterial().isLiquid()) breaks.add(new BuildAction(BuildActionType.BREAK, bp, null));
		}
		// Break from the top down, so nothing falls into the stage
		breaks.sort(Comparator.comparingInt((BuildAction a) -> -a.pos().getY()));

		buildActions.addAll(breaks);
		buildActions.addAll(supports);
		buildActions.addAll(bases);
		buildActions.addAll(noteblocks);
		buildActions.addAll(clicks);
		totalBuildActions = buildActions.size();
		totalMissingNotes = 0;
	}

	void loadDefaultBlocks(Collection<BlockPos> noteblockLocations, Collection<BlockPos> breakLocations) {
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -4; dz <= 4; dz++) {
				if (Math.abs(dx) == 4 && Math.abs(dz) == 4)  {
					noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + 0, position.getZ() + dz));
					noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + 2, position.getZ() + dz));
					breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + 1, position.getZ() + dz));
				}
				else {
					noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() - 1, position.getZ() + dz));
					noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + 2, position.getZ() + dz));
					breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + 0, position.getZ() + dz));
					breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + 1, position.getZ() + dz));
				}
			}
		}
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -4; dz <= 4; dz++) {
				if (withinBreakingDist(dx, -3, dz)) {
					noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() - 3, position.getZ() + dz));
				}
				if (withinBreakingDist(dx, 4, dz)) {
					noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + 4, position.getZ() + dz));
				}
			}
		}
	}

	void loadWideBlocks(Collection<BlockPos> noteblockLocations, Collection<BlockPos> breakLocations) {
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				if (withinBreakingDist(dx, 2, dz)) {
					noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + 2, position.getZ() + dz));
					if (withinBreakingDist(dx, -1, dz)) {
						noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() - 1, position.getZ() + dz));
						breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + 0, position.getZ() + dz));
						breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + 1, position.getZ() + dz));
					}
					else if (withinBreakingDist(dx, 0, dz)) {
						noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + 0, position.getZ() + dz));
						breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + 1, position.getZ() + dz));
					}
				}
				if (withinBreakingDist(dx, -3, dz)) {
					noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() - 3, position.getZ() + dz));
				}
				if (withinBreakingDist(dx, 4, dz)) {
					noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + 4, position.getZ() + dz));
				}
			}
		}
	}

	// This code was taken from Sk8kman fork of SongPlayer
	// Thanks Sk8kman and Lizard16 for this spherical stage design!
	void loadSphericalBlocks(Collection<BlockPos> noteblockLocations, Collection<BlockPos> breakLocations) {
		int[] yLayers = {-4, -2, -1, 0, 1, 2, 3, 4, 5, 6};

		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				for (int dy : yLayers) {
					int adx = Math.abs(dx);
					int adz = Math.abs(dz);
					switch(dy) {
						case -4: {
							if (adx < 3 && adz < 3) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							if ((adx == 3 ^ adz == 3) && (adx == 0 ^ adz == 0)) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							break;
						}
						case -2: { // also takes care of -3
							if (adz == 0 && adx == 0) { // prevents placing int the center
								break;
							}
							if (adz * adx > 9) { // prevents building out too far
								break;
							}
							if (adz + adx == 5 && adx != 0 && adz != 0) {
								// add noteblocks above and below here
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy + 1, position.getZ() + dz));
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy - 1, position.getZ() + dz));
								break;
							}
							if (adz * adx == 3) {
								// add noteblocks above and below here
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy + 1, position.getZ() + dz));
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy - 1, position.getZ() + dz));
								break;
							}
							if (adx < 3 && adz < 3 && adx + adz > 0) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy + 2, position.getZ() + dz));
								break;
							}
							if (adz == 0 ^ adx == 0) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy + 2, position.getZ() + dz));
								break;
							}
							if (adz * adx == 10) { // expecting one to be 2, and one to be 5.
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy + 2, position.getZ() + dz));
								break;
							}
							if (adz + adx == 6) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								if (adx == 5 ^ adz == 5) {
									breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy + 2, position.getZ() + dz));
								}
								break;
							}
							break;
						}
						case -1: {
							if (adx + adz == 7 || adx + adz == 0) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							break;
						}
						case 0: {
							int check = adx + adz;
							if ((check == 8 || check == 6) && adx * adz > 5) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							break;
						}
						case 1: {
							int addl1 = adx + adz;
							if (addl1 == 7 || addl1 == 3 || addl1 == 2) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							if (adx == 5 ^ adz == 5 && addl1 < 7) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							if (addl1 == 4 && adx * adz != 0) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							if (adx + adz < 7) {
								breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							break;
						}
						case 2: {
							int addl2 = adx + adz;
							if (adx == 5 || adz == 5) {
								break;
							}
							if (addl2 == 8 || addl2 == 6 || addl2 == 5 || addl2 == 1) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							if ((addl2 == 4) && (adx == 0 ^ adz == 0)) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							if (addl2 == 0) {
								breakLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							break;
						}
						case 3: {
							if (adx * adz == 12 || adx + adz == 0) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							if ((adx == 5 ^ adz == 5) && (adx < 2 ^ adz < 2)) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							if (adx > 3 || adz > 3) { // don't allow any more checks past 3 blocks out
								break;
							}
							if (adx + adz > 1 && adx + adz < 5) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							break;
						}
						case 4: {
							if (adx == 5 || adz == 5) {
								break;
							}
							if (adx + adz == 4 && adx * adz == 0) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							int addl4 = adx + adz;
							if (addl4 == 1 || addl4 == 5 || addl4 == 6) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							break;
						}
						case 5: {
							if (adx > 3 || adz > 3) {
								break;
							}
							int addl5 = adx + adz;
							if (addl5 > 1 && addl5 < 5) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							break;
						}
						case 6: {
							if (adx + adz < 2) {
								noteblockLocations.add(new BlockPos(position.getX() + dx, position.getY() + dy, position.getZ() + dz));
								break;
							}
							break;
						}
					}
					//all breaks lead here
				}
			}
		}
	}

	// Find available noteblocks in range for the player to use in survival only mode
	Map<BlockPos, Integer>[] loadSurvivalBlocks() {
		@SuppressWarnings("unchecked")
		Map<BlockPos, Integer>[] instrumentMap = new Map[20];
		for (int i = 0; i < 20; i++) {
			instrumentMap[i] = new TreeMap<>();
		}
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				for (int dy : new int[]{-1, 0, 1, 2, -2, 3, -3, 4, -4, 5, 6}) {
					BlockPos bp = position.offset(dx, dy, dz);
					BlockState bs = SongPlayer.MC.level.getBlockState(bp);
					BlockState aboveBs = SongPlayer.MC.level.getBlockState(bp.above());
					int noteId = NoteBlockNotes.getNoteId(bs);
					if (noteId >= 0 && aboveBs.isAir()) {
						int instrument = noteId / 25;
						int pitch = noteId % 25;
						instrumentMap[instrument].put(bp, pitch);
					}
				}
			}
		}
		return instrumentMap;
	}

	// This doesn't check for whether the block above the noteblock position is also reachable
	// Usually there is sky above you though so hopefully this doesn't cause a problem most of the time
	boolean withinBreakingDist(int dx, int dy, int dz) {
		double dy1 = dy + 0.5 - 1.62; // Standing eye height
		double dy2 = dy + 0.5 - 1.27; // Crouching eye height
		double r = reach - 0.00001;
		return dx*dx + dy1*dy1 + dz*dz < r*r && dx*dx + dy2*dy2 + dz*dz < r*r;
	}

	public boolean nothingToBuild() {
		if (usesNoNbtBuild()) {
			return buildActions.isEmpty();
		}
		if (!Config.getConfig().survivalOnly) {
			return requiredBreaks.isEmpty() && missingNotes.isEmpty();
		} else {
			return requiredClicks.isEmpty();
		}
	}

	public boolean hasBreakingModification() {
		for (Map.Entry<Integer, BlockPos> entry : noteblockPositions.entrySet()) {
			BlockState bs = SongPlayer.MC.level.getBlockState(entry.getValue());
			int actualNoteId = NoteBlockNotes.getNoteId(bs);
			if (actualNoteId < 0 || actualNoteId >= 500) {
				return true;
			}
			int actualInstrument = actualNoteId / 25;
			int actualPitch = actualNoteId % 25;
			int targetInstrument = entry.getKey() / 25;
			int targetPitch = entry.getKey() % 25;
			if (targetPitch != actualPitch) {
				return true;
			}
			if (targetInstrument != actualInstrument) {
				return true;
			}

			BlockState aboveBs = SongPlayer.MC.level.getBlockState(entry.getValue().above());
			if (!aboveBs.isAir() && !aboveBs.getMaterial().isLiquid()) {
				return true;
			}
		}
		return false;
	}

	public Vec3 getOriginBottomCenter() {
		return Vec3.atBottomCenterOf(position);
	}
}
