package xyz.orangeness.livemidi.client.config;

public enum LiveMidiLanguage {
	ENGLISH("en", "English"),
	FRENCH("fr", "Francais");

	private final String code;
	private final String label;

	LiveMidiLanguage(String code, String label) {
		this.code = code;
		this.label = label;
	}

	public String code() {
		return code;
	}

	public String label() {
		return label;
	}

	public static LiveMidiLanguage fromCode(String code) {
		for (LiveMidiLanguage language : values()) {
			if (language.code.equalsIgnoreCase(code)) {
				return language;
			}
		}
		return ENGLISH;
	}
}
