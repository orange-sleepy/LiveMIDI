package xyz.orangeness.livemidi.client.command;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.command.CommandSource;
import xyz.orangeness.livemidi.client.LiveMidiController;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class LiveMidiCommandSuggestions {
	private static final List<String> ROOT = List.of(
			"!start", "!stop", "!status", "!help", "!device", "!instrument", "!language",
			"!fakeplayer", "!rotate", "!swing", "!noclip", "!stage", "!velocity"
	);

	private LiveMidiCommandSuggestions() {
	}

	public static CompletableFuture<Suggestions> suggest(String input, SuggestionsBuilder builder) {
		LiveMidiController controller = LiveMidiController.getInstance();
		String normalized = input.toLowerCase(Locale.ROOT);
		String[] parts = normalized.split("\\s+");

		if (parts.length <= 1 && !normalized.endsWith(" ")) {
			return CommandSource.suggestMatching(ROOT, builder);
		}

		String root = parts[0];
		return switch (root) {
			case "!device" -> suggestDevice(normalized, builder, controller);
			case "!instrument" -> CommandSource.suggestMatching(controller.getInstrumentSuggestions(), builder);
			case "!language", "!lang" -> CommandSource.suggestMatching(controller.getLanguageSuggestions(), builder);
			case "!fakeplayer", "!rotate", "!swing", "!noclip" -> CommandSource.suggestMatching(controller.getBooleanSuggestions(), builder);
			case "!stage" -> CommandSource.suggestMatching(controller.getStageSuggestions(), builder);
			default -> null;
		};
	}

	private static CompletableFuture<Suggestions> suggestDevice(String input, SuggestionsBuilder builder, LiveMidiController controller) {
		String[] parts = input.split("\\s+");
		if (parts.length <= 2 && !input.endsWith(" select ")) {
			return CommandSource.suggestMatching(List.of("list", "select"), builder);
		}
		if (input.contains(" select")) {
			return CommandSource.suggestMatching(controller.getDeviceIndexSuggestions(), builder);
		}
		return null;
	}
}
