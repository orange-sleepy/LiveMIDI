package xyz.orangeness.livemidi.client.ui;

import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import xyz.orangeness.livemidi.client.config.LiveMidiLanguage;

import java.util.HashMap;
import java.util.Map;

public final class LiveMidiText {
	private static final Map<String, String> EN = new HashMap<>();
	private static final Map<String, String> FR = new HashMap<>();

	static {
		EN.put("prefix", "LiveMIDI");
		EN.put("no_world", "Join a world before starting LiveMIDI.");
		FR.put("no_world", "Ouvre un monde avant de lancer LiveMIDI.");
		EN.put("already_active", "LiveMIDI is already active.");
		FR.put("already_active", "LiveMIDI est deja actif.");
		EN.put("not_active", "LiveMIDI is not active.");
		FR.put("not_active", "LiveMIDI n'est pas actif.");
		EN.put("list_devices", "Available MIDI devices:");
		FR.put("list_devices", "Peripheriques MIDI detectes:");
		EN.put("no_devices", "No MIDI input device detected.");
		FR.put("no_devices", "Aucun peripherique MIDI d'entree detecte.");
		EN.put("selected_device", "Selected MIDI device: %s.");
		FR.put("selected_device", "Peripherique MIDI selectionne: %s.");
		EN.put("listening", "MIDI input started on %s.");
		FR.put("listening", "Ecoute MIDI active sur %s.");
		EN.put("stopped", "MIDI input stopped.");
		FR.put("stopped", "Ecoute MIDI arretee.");
		EN.put("waiting_build", "Building the LiveMIDI stage. MIDI input will start automatically when ready.");
		FR.put("waiting_build",
				"Construction de la scene LiveMIDI. L'ecoute demarrera automatiquement quand elle sera prete.");
		EN.put("building", "Building the LiveMIDI note block stage...");
		FR.put("building", "Construction de la scene de note blocks...");
		EN.put("stage_ready", "LiveMIDI stage ready. Multiplayer playback is active.");
		FR.put("stage_ready", "Scene LiveMIDI prete. Lecture multijoueur active.");
		EN.put("need_creative", "Switch to creative mode to build the LiveMIDI stage.");
		FR.put("need_creative", "Passe en creatif pour construire la scene LiveMIDI.");
		EN.put("rebuild_creative", "The stage changed. Switch to creative mode to rebuild it.");
		FR.put("rebuild_creative", "La scene a ete modifiee. Passe en creatif pour la reconstruire.");
		EN.put("rebuilding", "Stage changed. Rebuilding automatically...");
		FR.put("rebuilding", "Scene alteree. Reconstruction automatique...");
		EN.put("construction_interrupted", "Building stopped because creative mode is required.");
		FR.put("construction_interrupted", "Construction interrompue: le mode creatif est requis.");
		EN.put("auto_instrument", "Automatic instrument mode enabled.");
		FR.put("auto_instrument", "Mode instrument automatique reactive.");
		EN.put("forced_instrument", "Forced instrument set to %s.");
		FR.put("forced_instrument", "Instrument force sur %s.");
		EN.put("unknown_instrument", "Unknown instrument: %s.");
		FR.put("unknown_instrument", "Instrument inconnu: %s.");
		EN.put("unknown_stage", "Unknown stage type: %s.");
		FR.put("unknown_stage", "Type de scene inconnu: %s.");
		EN.put("stage_set", "Stage shape set to %s.");
		FR.put("stage_set", "Scene reglee sur %s.");
		EN.put("velocity_set", "Velocity threshold set to %s.");
		FR.put("velocity_set", "Seuil de velocite regle sur %s.");
		EN.put("language_set", "Language set to %s.");
		FR.put("language_set", "Langue reglee sur %s.");
		EN.put("toggle_on", "%s enabled.");
		FR.put("toggle_on", "%s active.");
		EN.put("toggle_off", "%s disabled.");
		FR.put("toggle_off", "%s desactive.");
		EN.put("server_moved", "LiveMIDI stopped because the server moved the player too far from the stage.");
		FR.put("server_moved", "LiveMIDI s'est arrete car le serveur a deplace le joueur trop loin de la scene.");
		EN.put("repairing", "Stage altered. Repairing...");
		FR.put("repairing", "Scene alteree. Reparation...");
		EN.put("live_now", "LiveMIDI Live");
		FR.put("live_now", "LiveMIDI en direct");
		EN.put("status_title", "LiveMIDI status:");
		FR.put("status_title", "Etat LiveMIDI:");
		EN.put("device_label", "Device");
		FR.put("device_label", "Peripherique");
		EN.put("listening_label", "Listening");
		FR.put("listening_label", "Ecoute active");
		EN.put("stage_label", "Stage");
		FR.put("stage_label", "Scene");
		EN.put("language_label", "Language");
		FR.put("language_label", "Langue");
		EN.put("yes", "yes");
		FR.put("yes", "oui");
		EN.put("no", "no");
		FR.put("no", "non");
	}

	private LiveMidiText() {
	}

	public static String tr(LiveMidiLanguage language, String key, Object... args) {
		String raw = map(language).getOrDefault(key, EN.getOrDefault(key, key));
		return String.format(raw, args);
	}

	public static MutableText info(LiveMidiLanguage language, String key, Object... args) {
		return prefixed(language, Formatting.GOLD, tr(language, key, args));
	}

	public static MutableText success(LiveMidiLanguage language, String key, Object... args) {
		return prefixed(language, Formatting.GREEN, tr(language, key, args));
	}

	public static MutableText error(LiveMidiLanguage language, String key, Object... args) {
		return prefixed(language, Formatting.RED, tr(language, key, args));
	}

	public static MutableText rawInfo(String message) {
		return Text.literal(message).formatted(Formatting.YELLOW);
	}

	public static MutableText actionBar(LiveMidiLanguage language, String key, Formatting color, Object... args) {
		return Text.empty()
				.append(Text.literal("[" + tr(language, "prefix") + "] ").formatted(Formatting.DARK_AQUA))
				.append(Text.literal(tr(language, key, args)).formatted(color));
	}

	public static MutableText labeled(LiveMidiLanguage language, String label, String value) {
		return Text.empty()
				.append(Text.literal(label + ": ").formatted(Formatting.GOLD))
				.append(Text.literal(value).formatted(Formatting.AQUA));
	}

	private static MutableText prefixed(LiveMidiLanguage language, Formatting color, String message) {
		return Text.empty()
				.append(Text.literal("[" + tr(language, "prefix") + "] ").formatted(Formatting.DARK_AQUA))
				.append(Text.literal(message).formatted(color));
	}

	private static Map<String, String> map(LiveMidiLanguage language) {
		return language == LiveMidiLanguage.FRENCH ? FR : EN;
	}
}
