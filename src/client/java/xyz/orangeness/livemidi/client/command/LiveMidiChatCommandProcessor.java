package xyz.orangeness.livemidi.client.command;

import xyz.orangeness.livemidi.client.LiveMidiController;

import java.util.Locale;

public final class LiveMidiChatCommandProcessor {
	private LiveMidiChatCommandProcessor() {
	}

	public static boolean processChatMessage(String message) {
		if (!message.startsWith("!")) {
			return false;
		}

		String commandLine = message.substring(1).trim();
		if (commandLine.isEmpty()) {
			return true;
		}

		String[] parts = commandLine.split("\\s+");
		String root = parts[0].toLowerCase(Locale.ROOT);
		LiveMidiController controller = LiveMidiController.getInstance();

		try {
			return switch (root) {
				case "start" -> {
					controller.start();
					yield true;
				}
				case "stop" -> {
					controller.stop();
					yield true;
				}
				case "status" -> {
					controller.status();
					yield true;
				}
				case "language", "lang" -> {
					handleLanguage(controller, parts);
					yield true;
				}
				case "instrument" -> {
					handleInstrument(controller, parts);
					yield true;
				}
				case "device" -> {
					handleDevice(controller, parts);
					yield true;
				}
				case "fakeplayer" -> {
					controller.toggleFakePlayer(readToggle(parts));
					yield true;
				}
				case "rotate" -> {
					controller.toggleRotate(readToggle(parts));
					yield true;
				}
				case "swing" -> {
					controller.toggleSwing(readToggle(parts));
					yield true;
				}
				case "noclip" -> {
					controller.toggleNoclip(readToggle(parts));
					yield true;
				}
				case "stage" -> {
					handleStage(controller, parts);
					yield true;
				}
				case "velocity" -> {
					handleVelocity(controller, parts);
					yield true;
				}
				case "help" -> {
					controller.showHelp();
					yield true;
				}
				default -> {
					controller.showHelp();
					yield true;
				}
			};
		} catch (NumberFormatException ignored) {
			controller.showHelp();
			return true;
		}
	}

	private static void handleLanguage(LiveMidiController controller, String[] parts) {
		if (parts.length >= 2) {
			controller.setLanguage(parts[1]);
		} else {
			controller.showHelp();
		}
	}

	private static void handleInstrument(LiveMidiController controller, String[] parts) {
		if (parts.length >= 2) {
			controller.setInstrumentOverride(parts[1]);
		} else {
			controller.toggleInstrumentAuto();
		}
	}

	private static void handleDevice(LiveMidiController controller, String[] parts) {
		if (parts.length == 1 || "list".equalsIgnoreCase(parts[1])) {
			controller.listDevices();
			return;
		}
		if ("select".equalsIgnoreCase(parts[1]) && parts.length >= 3) {
			controller.selectDevice(Integer.parseInt(parts[2]));
			return;
		}
		controller.showHelp();
	}

	private static void handleStage(LiveMidiController controller, String[] parts) {
		if (parts.length >= 2) {
			controller.setStageType(parts[1]);
		} else {
			controller.showHelp();
		}
	}

	private static void handleVelocity(LiveMidiController controller, String[] parts) {
		if (parts.length >= 2) {
			controller.setVelocityThreshold(Integer.parseInt(parts[1]));
		} else {
			controller.showHelp();
		}
	}

	private static Boolean readToggle(String[] parts) {
		if (parts.length < 2) {
			return null;
		}

		return switch (parts[1].toLowerCase(Locale.ROOT)) {
			case "on", "true", "1", "yes" -> Boolean.TRUE;
			case "off", "false", "0", "no" -> Boolean.FALSE;
			default -> null;
		};
	}
}
