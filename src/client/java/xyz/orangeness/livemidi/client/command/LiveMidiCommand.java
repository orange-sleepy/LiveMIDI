package xyz.orangeness.livemidi.client.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.command.CommandSource;
import xyz.orangeness.livemidi.client.LiveMidiController;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public final class LiveMidiCommand {
	private LiveMidiCommand() {
	}

	public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		LiveMidiController controller = LiveMidiController.getInstance();

		dispatcher.register(literal("lm")
				.then(literal("start").executes(context -> run(() -> controller.start())))
				.then(literal("stop").executes(context -> run(() -> controller.stop())))
				.then(literal("status").executes(context -> run(controller::status)))
				.then(literal("device")
						.then(literal("list").executes(context -> run(controller::listDevices)))
						.then(literal("select")
								.then(argument("index", IntegerArgumentType.integer(0))
										.suggests((context, builder) -> CommandSource
												.suggestMatching(controller.getDeviceIndexSuggestions(), builder))
										.executes(context -> run(() -> controller
												.selectDevice(IntegerArgumentType.getInteger(context, "index")))))))
				.then(literal("instrument")
						.executes(context -> run(controller::toggleInstrumentAuto))
						.then(argument("type", StringArgumentType.word())
								.suggests((context, builder) -> CommandSource
										.suggestMatching(controller.getInstrumentSuggestions(), builder))
								.executes(context -> run(() -> controller
										.setInstrumentOverride(StringArgumentType.getString(context, "type"))))))
				.then(literal("language")
						.then(argument("code", StringArgumentType.word())
								.suggests((context, builder) -> CommandSource
										.suggestMatching(controller.getLanguageSuggestions(), builder))
								.executes(context -> run(
										() -> controller.setLanguage(StringArgumentType.getString(context, "code"))))))
				.then(literal("fakeplayer")
						.executes(context -> run(() -> controller.toggleFakePlayer(null)))
						.then(argument("enabled", StringArgumentType.word())
								.suggests((context, builder) -> CommandSource
										.suggestMatching(controller.getBooleanSuggestions(), builder))
								.executes(context -> run(() -> controller.toggleFakePlayer(
										parseBoolean(StringArgumentType.getString(context, "enabled")))))))
				.then(literal("rotate")
						.executes(context -> run(() -> controller.toggleRotate(null)))
						.then(argument("enabled", StringArgumentType.word())
								.suggests((context, builder) -> CommandSource
										.suggestMatching(controller.getBooleanSuggestions(), builder))
								.executes(context -> run(() -> controller.toggleRotate(
										parseBoolean(StringArgumentType.getString(context, "enabled")))))))
				.then(literal("swing")
						.executes(context -> run(() -> controller.toggleSwing(null)))
						.then(argument("enabled", StringArgumentType.word())
								.suggests((context, builder) -> CommandSource
										.suggestMatching(controller.getBooleanSuggestions(), builder))
								.executes(context -> run(() -> controller
										.toggleSwing(parseBoolean(StringArgumentType.getString(context, "enabled")))))))
				.then(literal("noclip")
						.executes(context -> run(() -> controller.toggleNoclip(null)))
						.then(argument("enabled", StringArgumentType.word())
								.suggests((context, builder) -> CommandSource
										.suggestMatching(controller.getBooleanSuggestions(), builder))
								.executes(context -> run(() -> controller.toggleNoclip(
										parseBoolean(StringArgumentType.getString(context, "enabled")))))))
				.then(literal("stage")
						.then(argument("type", StringArgumentType.word())
								.suggests((context, builder) -> CommandSource
										.suggestMatching(controller.getStageSuggestions(), builder))
								.executes(context -> run(
										() -> controller.setStageType(StringArgumentType.getString(context, "type"))))))
				.then(literal("velocity")
						.then(argument("threshold", IntegerArgumentType.integer(0, 127))
								.executes(context -> run(() -> controller
										.setVelocityThreshold(IntegerArgumentType.getInteger(context, "threshold"))))))
				.then(literal("help").executes(context -> run(controller::showHelp))));
	}

	private static int run(Runnable runnable) {
		runnable.run();
		return 1;
	}

	private static Boolean parseBoolean(String value) {
		return switch (value.toLowerCase()) {
			case "on", "true", "yes", "1" -> Boolean.TRUE;
			case "off", "false", "no", "0" -> Boolean.FALSE;
			default -> null;
		};
	}
}
