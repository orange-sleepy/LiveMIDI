package xyz.orangeness.livemidi.client.playing;

import com.github.hhhzzzsss.songplayer.Config;
import com.github.hhhzzzsss.songplayer.FakePlayerEntity;
import com.github.hhhzzzsss.songplayer.Util;
import com.github.hhhzzzsss.songplayer.conversion.MidiConverter;
import com.github.hhhzzzsss.songplayer.mixin.ClientPlayerInteractionManagerAccessor;
import com.github.hhhzzzsss.songplayer.playing.ProgressDisplay;
import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.github.hhhzzzsss.songplayer.song.Instrument;
import com.github.hhhzzzsss.songplayer.song.Note;
import com.github.hhhzzzsss.songplayer.song.Song;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import xyz.orangeness.livemidi.client.LiveMidiController;
import xyz.orangeness.livemidi.client.config.LiveMidiLanguage;
import xyz.orangeness.livemidi.client.midi.LiveMidiNoteEvent;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class LiveSongPlayer {
	private static final String[] INSTRUMENT_NAMES = {
			"harp",
			"basedrum",
			"snare",
			"hat",
			"bass",
			"flute",
			"bell",
			"guitar",
			"chime",
			"xylophone",
			"iron_xylophone",
			"cow_bell",
			"didgeridoo",
			"bit",
			"banjo",
			"pling"
	};
	private static final LiveSongPlayer INSTANCE = new LiveSongPlayer();

	private final MinecraftClient client = MinecraftClient.getInstance();
	private final Queue<LiveMidiNoteEvent> pendingNotes = new ConcurrentLinkedQueue<>();
	private final Song stageSong = createStageSong();

	private Stage stage;
	private Stage lastStage;
	private FakePlayerEntity fakePlayer;
	private Instrument forcedInstrument;
	private Stage.StageType builtStageType = Config.getConfig().stageType;
	private boolean sessionActive;
	private boolean building;
	private boolean ready;
	private boolean stageLayoutDirty;
	private boolean waitingForCreativeMode;
	private boolean rebuildingExistingStage;
	private boolean mobilityStateCaptured;
	private boolean originalAllowFlying;
	private boolean originalFlying;
	private GameMode originalGamemode = GameMode.SURVIVAL;
	public boolean wasFlying;
	private int buildSlot = -1;
	private ItemStack previousHotbarStack = ItemStack.EMPTY;
	private int buildEndDelay;
	private double breakAllowance;
	private double placeAllowance;
	private BlockPos pendingStagePosition;
	private Vec3d returnPosition = Vec3d.ZERO;
	private float returnYaw;
	private float returnPitch;

	private LiveSongPlayer() {
	}

	public static LiveSongPlayer getInstance() {
		return INSTANCE;
	}

	private static Song createStageSong() {
		Song song = new Song("LiveMIDI Stage");
		Arrays.fill(song.requiredNotes, true);
		return song;
	}

	public void queueNote(LiveMidiNoteEvent note) {
		pendingNotes.add(note);
	}

	public void tick() {
		if (shouldResetBecauseWorldIsUnavailable()) {
			return;
		}

		if (sessionActive) {
			maintainClientMobility();
			maintainFakePlayer();
		}

		if (waitingForCreativeMode && isCreativeMode()) {
			waitingForCreativeMode = false;
			if (rebuildingExistingStage && stage != null) {
				rebuildingExistingStage = false;
				if (buildSlot == -1) {
					getAndSaveBuildSlot();
				}
				pendingNotes.clear();
				building = true;
				ready = false;
				buildEndDelay = 0;
				stage.sendMovementPacketToStagePosition();
				LiveMidiController.getInstance().sendAlert("repairing", net.minecraft.util.Formatting.YELLOW);
			} else {
				beginStageBuild();
			}
			return;
		}

		if (building) {
			handleBuilding();
			return;
		}

		if (!sessionActive || !ready) {
			return;
		}

		if (!ensureStageStillPlayable()) {
			return;
		}

		setLiveProgressDisplay();
		playPendingNotes();
	}

	public boolean beginStageBuild() {
		if (shouldResetBecauseWorldIsUnavailable()) {
			sendClientMessage(Text.literal("Join a world before starting LiveMIDI."));
			return false;
		}

		if (!isCurrentStageReusable()) {
			pendingStagePosition = client.player.getBlockPos();
			if (!isCreativeMode()) {
				if (Config.getConfig().autoSwitchGameModes) {
					activateSession();
					waitingForCreativeMode = true;
					sendCommand(Config.getConfig().creativeCommand);
					sendClientMessage(LiveMidiController.getInstance().getLanguage() != null
							? xyz.orangeness.livemidi.client.ui.LiveMidiText
									.info(LiveMidiController.getInstance().getLanguage(), "need_creative")
							: Text.literal("Switching to creative..."));
					return true;
				}
				sendClientMessage(Text.literal("Switch to creative mode to build the LiveMIDI stage."));
				return false;
			}

			stage = new Stage();
			if (pendingStagePosition != null) {
				stage.position = pendingStagePosition;
			}
			lastStage = stage;
			ready = false;
			builtStageType = Config.getConfig().stageType;
			stageLayoutDirty = false;
			buildEndDelay = 0;
			breakAllowance = 0.0;
			placeAllowance = 0.0;
		}

		activateSession();
		stage.checkBuildStatus(stageSong);

		if (stage.nothingToBuild()) {
			building = false;
			ready = true;
			lastStage = stage;
			restoreOriginalGamemodeIfNeeded();
			return true;
		}

		if (!isCreativeMode()) {
			stop();
			sendClientMessage(
					Text.literal("The stage must be built in creative mode before MIDI input can start."));
			return false;
		}

		if (buildSlot == -1) {
			getAndSaveBuildSlot();
		}

		pendingNotes.clear();
		building = true;
		ready = false;
		rebuildingExistingStage = false;
		lastStage = stage;
		stage.sendMovementPacketToStagePosition();
		LiveMidiController.getInstance().sendAlert("building", net.minecraft.util.Formatting.GOLD);
		return true;
	}

	public void stop() {
		stop(true);
	}

	private void stop(boolean restoreReturnPosition) {
		boolean shouldRestoreReturnPosition = restoreReturnPosition
				&& (sessionActive || building || ready || waitingForCreativeMode);
		pendingNotes.clear();
		building = false;
		sessionActive = false;
		waitingForCreativeMode = false;
		rebuildingExistingStage = false;
		pendingStagePosition = null;
		restoreBuildSlot();
		restoreOriginalGamemodeIfNeeded();
		restoreMobility();
		if (shouldRestoreReturnPosition) {
			restoreReturnPosition();
		}
		removeFakePlayer();
	}

	public void resetForWorldChange() {
		stop(false);
		ready = false;
		stage = null;
		lastStage = null;
		stageLayoutDirty = false;
	}

	public boolean shouldResetBecauseWorldIsUnavailable() {
		return client.player == null || client.world == null || client.interactionManager == null;
	}

	public boolean isBuilding() {
		return building;
	}

	public boolean isReady() {
		return ready;
	}

	public boolean isSessionActive() {
		return sessionActive;
	}

	public Instrument getForcedInstrument() {
		return forcedInstrument;
	}

	public void setForcedInstrument(Instrument forcedInstrument) {
		this.forcedInstrument = forcedInstrument;
	}

	public void markStageLayoutDirty() {
		stageLayoutDirty = true;
	}

	public Stage getLastStage() {
		return lastStage;
	}

	public FakePlayerEntity getFakePlayer() {
		return fakePlayer;
	}

	public void setFakePlayerSneaking(boolean sneaking) {
		if (fakePlayer != null) {
			fakePlayer.setSneaking(sneaking);
			fakePlayer.setPose(
					sneaking ? net.minecraft.entity.EntityPose.CROUCHING : net.minecraft.entity.EntityPose.STANDING);
		}
	}

	public void copyFakePlayerStagePositionAndLook() {
		if (fakePlayer != null) {
			fakePlayer.copyStagePosAndPlayerLook();
		}
	}

	public void sendClientMessage(Text text) {
		Util.showChatMessage(text);
	}

	private void activateSession() {
		if (!sessionActive) {
			sessionActive = true;
			captureMobilityState();
			if (client.interactionManager != null) {
				originalGamemode = client.interactionManager.getCurrentGameMode();
			}
			if (client.player != null) {
				returnPosition = new Vec3d(client.player.getX(), client.player.getY(), client.player.getZ());
				returnYaw = client.player.getYaw();
				returnPitch = client.player.getPitch();
			}
		}
	}

	private void captureMobilityState() {
		if (mobilityStateCaptured || client.player == null) {
			return;
		}

		originalAllowFlying = client.player.getAbilities().allowFlying;
		originalFlying = client.player.getAbilities().flying;
		wasFlying = originalFlying;
		mobilityStateCaptured = true;
	}

	private void restoreMobility() {
		if (!mobilityStateCaptured || client.player == null) {
			mobilityStateCaptured = false;
			return;
		}

		client.player.getAbilities().allowFlying = originalAllowFlying;
		client.player.getAbilities().flying = originalAllowFlying && originalFlying;
		mobilityStateCaptured = false;
	}

	private void restoreReturnPosition() {
		if (client.player == null) {
			return;
		}

		client.player.refreshPositionAndAngles(returnPosition.x, returnPosition.y, returnPosition.z, returnYaw,
				returnPitch);
		client.player.setVelocity(Vec3d.ZERO);
	}

	private void maintainClientMobility() {
		if (client.player == null) {
			return;
		}

		captureMobilityState();
		wasFlying = client.player.getAbilities().flying;
		client.player.getAbilities().allowFlying = true;
	}

	private void maintainFakePlayer() {
		if (Config.getConfig().showFakePlayer && fakePlayer == null) {
			fakePlayer = new FakePlayerEntity();
		}
		if (!Config.getConfig().showFakePlayer && fakePlayer != null) {
			removeFakePlayer();
		}
		if (fakePlayer != null) {
			fakePlayer.getInventory().clone(client.player.getInventory());
			if (!Config.getConfig().rotate) {
				fakePlayer.copyStagePosAndPlayerLook();
			}
		}
	}

	private void removeFakePlayer() {
		if (fakePlayer != null) {
			fakePlayer.remove(net.minecraft.entity.Entity.RemovalReason.DISCARDED);
			fakePlayer = null;
		}
	}

	private boolean isCurrentStageReusable() {
		if (stage == null || client.player == null) {
			return false;
		}
		if (stageLayoutDirty || builtStageType != Config.getConfig().stageType) {
			return false;
		}
		if (!Objects.equals(stage.worldName, Util.getWorldName())) {
			return false;
		}
		if (!Objects.equals(stage.serverIdentifier, Util.getServerIdentifier())) {
			return false;
		}
		return Objects.equals(stage.position, client.player.getBlockPos());
	}

	private void handleBuilding() {
		if (stage == null) {
			building = false;
			return;
		}

		stage.sendMovementPacketToStagePosition();
		setBuildProgressDisplay();
		if (buildEndDelay > 0) {
			buildEndDelay--;
			return;
		}

		if (!isCreativeMode()) {
			building = false;
			restoreBuildSlot();
			stop();
			LiveMidiController.getInstance().sendAlert("construction_interrupted", net.minecraft.util.Formatting.RED);
			return;
		}

		if (stage.nothingToBuild()) {
			stage.checkBuildStatus(stageSong);
			if (stage.nothingToBuild()) {
				building = false;
				ready = true;
				restoreBuildSlot();
				restoreOriginalGamemodeIfNeeded();
				LiveMidiController.getInstance().sendAlert("stage_ready", net.minecraft.util.Formatting.GREEN);
				return;
			}
		}

		if (!stage.requiredBreaks.isEmpty()) {
			incrementBreakAllowance();
			while (consumeBreakAllowance()) {
				if (stage.requiredBreaks.isEmpty()) {
					break;
				}
				attackBlock(stage.requiredBreaks.pollFirst());
			}
			buildEndDelay = 4;
			return;
		}

		if (!stage.missingNotes.isEmpty()) {
			incrementPlaceAllowance();
			while (consumePlaceAllowance()) {
				if (stage.missingNotes.isEmpty()) {
					break;
				}

				int desiredNoteId = stage.missingNotes.pollFirst();
				BlockPos blockPos = stage.noteblockPositions.get(desiredNoteId);
				if (blockPos == null) {
					continue;
				}

				BlockState currentState = client.world.getBlockState(blockPos);
				if (!currentState.isAir() && !currentState.isLiquid()) {
					attackBlock(blockPos);
				}

				holdNoteblock(desiredNoteId, buildSlot);
				placeBlock(blockPos);
			}
			buildEndDelay = 4;
		}
	}

	private boolean ensureStageStillPlayable() {
		if (stage == null) {
			return false;
		}

		if (!stage.hasBreakingModification()) {
			return true;
		}

		stage.checkBuildStatus(stageSong);
		if (stage.nothingToBuild()) {
			return true;
		}

		if (!isCreativeMode()) {
			if (Config.getConfig().autoSwitchGameModes) {
				waitingForCreativeMode = true;
				rebuildingExistingStage = true;
				sendCommand(Config.getConfig().creativeCommand);
				return false;
			}
			LiveMidiController.getInstance().sendAlert("rebuild_creative", net.minecraft.util.Formatting.RED);
			stop();
			ready = false;
			return false;
		}

		if (buildSlot == -1) {
			getAndSaveBuildSlot();
		}

		pendingNotes.clear();
		building = true;
		ready = false;
		rebuildingExistingStage = true;
		buildEndDelay = 0;
		stage.sendMovementPacketToStagePosition();
		LiveMidiController.getInstance().sendAlert("repairing", net.minecraft.util.Formatting.YELLOW);
		return false;
	}

	private void playPendingNotes() {
		boolean somethingPlayed = false;
		LiveMidiNoteEvent event;
		while ((event = pendingNotes.poll()) != null) {
			if (event.velocity() < Config.getConfig().velocityThreshold) {
				continue;
			}

			int noteId = resolveNoteId(event);
			if (noteId < 0) {
				continue;
			}

			BlockPos noteBlockPos = stage.noteblockPositions.get(noteId);
			if (noteBlockPos == null) {
				continue;
			}

			attackBlock(noteBlockPos);
			somethingPlayed = true;
		}

		if (somethingPlayed) {
			stopAttack();
		}
	}

	private int resolveNoteId(LiveMidiNoteEvent event) {
		if (forcedInstrument != null) {
			return forcedInstrument.instrumentId * 25 + foldPitchIntoRange(forcedInstrument, event.pitch());
		}

		if (event.channel() == 9) {
			return MidiConverter.percussionMap.getOrDefault(event.pitch(), -1);
		}

		int scaledVelocity = Math.max(1, (event.velocity() * 100) / 127);
		Note note = MidiConverter.getMidiInstrumentNote(event.program(), event.pitch(), scaledVelocity, 0);
		if (note != null) {
			return note.noteId;
		}

		Instrument[] candidates = MidiConverter.instrumentMap.get(event.program());
		if (candidates != null && candidates.length > 0) {
			Instrument fallbackInstrument = candidates[0];
			return fallbackInstrument.instrumentId * 25 + foldPitchIntoRange(fallbackInstrument, event.pitch());
		}

		return -1;
	}

	private int foldPitchIntoRange(Instrument instrument, int midiPitch) {
		int note = midiPitch - instrument.offset;
		while (note < 0) {
			note += 12;
		}
		while (note > 24) {
			note -= 12;
		}
		return MathHelper.clamp(note, 0, 24);
	}

	private void setBuildProgressDisplay() {
		int total = Math.max(stage.totalMissingNotes, 1);
		int placed = total - stage.missingNotes.size();
		LiveMidiLanguage language = LiveMidiController.getInstance().getLanguage();
		String modeLabel = language == LiveMidiLanguage.FRENCH
				? (rebuildingExistingStage ? "reparation scene" : "construction scene")
				: (rebuildingExistingStage ? "repairing stage" : "building stage");
		MutableText bottomText = Text.empty()
				.append(Text.literal("[LiveMIDI] ").formatted(net.minecraft.util.Formatting.DARK_AQUA))
				.append(Text.literal(modeLabel + " ")
						.formatted(rebuildingExistingStage ? net.minecraft.util.Formatting.YELLOW
								: net.minecraft.util.Formatting.GOLD))
				.append(Text.literal(placed + "/" + total).formatted(net.minecraft.util.Formatting.AQUA));
		MutableText topText = Text.empty();
		ProgressDisplay.getInstance().setText(bottomText, topText);
	}

	private void setLiveProgressDisplay() {
		MutableText bottomText = Text.empty()
				.append(Text.literal("[LiveMIDI] ").formatted(net.minecraft.util.Formatting.DARK_AQUA))
				.append(Text.literal(
						LiveMidiController.getInstance().getLanguage().code().equals("fr") ? "en direct" : "live")
						.formatted(net.minecraft.util.Formatting.GREEN));
		MutableText topText = Text.empty();
		ProgressDisplay.getInstance().setText(bottomText, topText);
	}

	private boolean isCreativeMode() {
		return client.interactionManager != null && client.interactionManager.getCurrentGameMode() == GameMode.CREATIVE;
	}

	private void holdNoteblock(int id, int slot) {
		client.player.getInventory().setSelectedSlot(slot);
		((ClientPlayerInteractionManagerAccessor) client.interactionManager).invokeSyncSelectedSlot();

		int instrument = id / 25;
		int note = id % 25;
		ItemStack noteblockStack = Items.NOTE_BLOCK.getDefaultStack();
		noteblockStack.set(DataComponentTypes.BLOCK_STATE, new BlockStateComponent(Map.of(
				"instrument", INSTRUMENT_NAMES[instrument],
				"note", Integer.toString(note))));
		client.player.getInventory().setStack(slot, noteblockStack);
		client.interactionManager.clickCreativeStack(noteblockStack, 36 + slot);
	}

	private void placeBlock(BlockPos blockPos) {
		double fx = Math.max(0.0, Math.min(1.0, stage.position.getX() + 0.5 - blockPos.getX()));
		double fy = Math.max(0.0, Math.min(1.0, stage.position.getY() - blockPos.getY()));
		double fz = Math.max(0.0, Math.min(1.0, stage.position.getZ() + 0.5 - blockPos.getZ()));
		Vec3d hitPos = new Vec3d(blockPos.getX() + fx, blockPos.getY() + fy, blockPos.getZ() + fz);

		doRotateIfNeeded(hitPos.x, hitPos.y, hitPos.z);
		client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND,
				new BlockHitResult(hitPos, Direction.UP, blockPos, false));
		doSwingIfNeeded();
	}

	private void attackBlock(BlockPos blockPos) {
		doRotateIfNeeded(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
		client.interactionManager.attackBlock(blockPos, Direction.UP);
		doSwingIfNeeded();
	}

	private void stopAttack() {
		client.interactionManager.cancelBlockBreaking();
	}

	private void doRotateIfNeeded(double lookX, double lookY, double lookZ) {
		if (!Config.getConfig().rotate || lastStage == null) {
			return;
		}

		double x = lookX - (lastStage.position.getX() + 0.5);
		double y = lookY - (lastStage.position.getY() + client.player.getStandingEyeHeight());
		double z = lookZ - (lastStage.position.getZ() + 0.5);
		double horizontal = Math.sqrt(x * x + z * z);
		float pitch = MathHelper.wrapDegrees((float) (-(MathHelper.atan2(y, horizontal) * 57.2957763671875)));
		float yaw = MathHelper.wrapDegrees((float) (MathHelper.atan2(z, x) * 57.2957763671875) - 90.0f);

		if (fakePlayer != null) {
			fakePlayer.setPitch(pitch);
			fakePlayer.setYaw(yaw);
			fakePlayer.setHeadYaw(yaw);
		}

		client.player.networkHandler.getConnection().send(new PlayerMoveC2SPacket.Full(
				lastStage.position.getX() + 0.5,
				lastStage.position.getY(),
				lastStage.position.getZ() + 0.5,
				yaw,
				pitch,
				true,
				false));
	}

	private void doSwingIfNeeded() {
		if (Config.getConfig().swing) {
			client.player.swingHand(Hand.MAIN_HAND);
			if (fakePlayer != null) {
				fakePlayer.swingHand(Hand.MAIN_HAND);
			}
		}
	}

	private void getAndSaveBuildSlot() {
		buildSlot = client.player.getInventory().getSwappableHotbarSlot();
		previousHotbarStack = client.player.getInventory().getStack(buildSlot).copy();
	}

	private void restoreBuildSlot() {
		if (buildSlot == -1 || client.player == null || client.interactionManager == null) {
			buildSlot = -1;
			previousHotbarStack = ItemStack.EMPTY;
			return;
		}

		client.player.getInventory().setStack(buildSlot, previousHotbarStack);
		if (isCreativeMode()) {
			client.interactionManager.clickCreativeStack(previousHotbarStack, 36 + buildSlot);
		}
		buildSlot = -1;
		previousHotbarStack = ItemStack.EMPTY;
	}

	private void restoreOriginalGamemodeIfNeeded() {
		if (!Config.getConfig().autoSwitchGameModes || client.interactionManager == null || originalGamemode == null) {
			return;
		}
		if (client.interactionManager.getCurrentGameMode() == originalGamemode) {
			return;
		}
		if (originalGamemode == GameMode.SURVIVAL) {
			sendCommand(Config.getConfig().survivalCommand);
		} else if (originalGamemode == GameMode.CREATIVE) {
			sendCommand(Config.getConfig().creativeCommand);
		}
	}

	private void sendCommand(String command) {
		if (command != null && !command.isBlank()) {
			Util.sendCommand(command);
		}
	}

	private void incrementBreakAllowance() {
		breakAllowance += Config.getConfig().breakSpeed / 20.0;
	}

	private boolean consumeBreakAllowance() {
		if (breakAllowance >= 1.0) {
			breakAllowance--;
			return true;
		}
		return false;
	}

	private void incrementPlaceAllowance() {
		placeAllowance += Config.getConfig().placeSpeed / 20.0;
	}

	private boolean consumePlaceAllowance() {
		if (placeAllowance >= 1.0) {
			placeAllowance--;
			return true;
		}
		return false;
	}
}
