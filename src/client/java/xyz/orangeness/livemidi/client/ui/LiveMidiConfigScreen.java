package xyz.orangeness.livemidi.client.ui;

import com.github.hhhzzzsss.songplayer.Config;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import xyz.orangeness.livemidi.client.LiveMidiController;
import xyz.orangeness.livemidi.client.config.LiveMidiLanguage;

import java.util.ArrayList;
import java.util.List;

public class LiveMidiConfigScreen extends Screen {
	private final Screen parent;
	private final LiveMidiController controller = LiveMidiController.getInstance();
	private final List<SectionInfo> sections = new ArrayList<>();

	private record SectionInfo(String title, int y) {
	}

	public LiveMidiConfigScreen(Screen parent) {
		super(Text.literal("LiveMIDI Settings"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		sections.clear();
		int centerX = this.width / 2;
		int buttonWidth = 200;
		int y = 40;

		sections.add(new SectionInfo("General", y - 10));

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				Text.literal("Language: " + controller.getLanguage().label()).formatted(Formatting.AQUA), b -> {
					LiveMidiLanguage next = controller.getLanguage() == LiveMidiLanguage.ENGLISH
							? LiveMidiLanguage.FRENCH
							: LiveMidiLanguage.ENGLISH;
					controller.setLanguage(next.code());
					b.setMessage(
							Text.literal("Language: " + controller.getLanguage().label()).formatted(Formatting.AQUA));
				}));
		y += 24;

		y += 6;
		sections.add(new SectionInfo("MIDI Device", y - 10));

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				Text.literal("Choose MIDI Device").formatted(Formatting.GREEN), b -> {
					if (client != null) {
						client.setScreen(new LiveMidiDeviceListScreen(this));
					}
				}));
		y += 24;

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				Text.literal("Selected: " + controller.getMidiDeviceManager().getSelectedDeviceLabel())
						.formatted(Formatting.YELLOW),
				b -> {
					if (client != null) {
						client.setScreen(new LiveMidiDeviceListScreen(this));
					}
				})).active = false;
		y += 32;

		sections.add(new SectionInfo("Visual Options", y - 10));

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				toggleText("Fake Player", Config.getConfig().showFakePlayer), b -> {
					controller.toggleFakePlayer(null);
					b.setMessage(toggleText("Fake Player", Config.getConfig().showFakePlayer));
				}));
		y += 24;

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				toggleText("Rotate to Notes", Config.getConfig().rotate), b -> {
					controller.toggleRotate(null);
					b.setMessage(toggleText("Rotate to Notes", Config.getConfig().rotate));
				}));
		y += 24;

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				toggleText("Swing Animation", Config.getConfig().swing), b -> {
					controller.toggleSwing(null);
					b.setMessage(toggleText("Swing Animation", Config.getConfig().swing));
				}));
		y += 28;

		sections.add(new SectionInfo("Advanced", y - 10));

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				toggleText("Freecam Noclip", Config.getConfig().flightNoclip), b -> {
					controller.toggleNoclip(null);
					b.setMessage(toggleText("Freecam Noclip", Config.getConfig().flightNoclip));
				}));
		y += 24;

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				toggleText("Auto Switch Gamemode", Config.getConfig().autoSwitchGameModes), b -> {
					Config.getConfig().autoSwitchGameModes = !Config.getConfig().autoSwitchGameModes;
					Config.saveConfigWithErrorHandling();
					b.setMessage(toggleText("Auto Switch Gamemode", Config.getConfig().autoSwitchGameModes));
				}));
		y += 24;

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				Text.literal("Stage Shape: " + Config.getConfig().stageType.name().toLowerCase())
						.formatted(Formatting.LIGHT_PURPLE),
				b -> {
					String next = switch (Config.getConfig().stageType) {
						case DEFAULT -> "wide";
						case WIDE -> "spherical";
						case SPHERICAL -> "default";
					};
					controller.setStageType(next);
					b.setMessage(Text.literal("Stage Shape: " + Config.getConfig().stageType.name().toLowerCase())
							.formatted(Formatting.LIGHT_PURPLE));
				}));
		y += 32;

		addDrawableChild(button(centerX - buttonWidth / 2, y, buttonWidth,
				Text.literal("Done").formatted(Formatting.BOLD), b -> close()));
	}

	private ButtonWidget button(int x, int y, int width, Text text, ButtonWidget.PressAction action) {
		return ButtonWidget.builder(text, action).dimensions(x, y, width, 20).build();
	}

	private Text toggleText(String label, boolean enabled) {
		String status = enabled ? "ON" : "OFF";
		Formatting color = enabled ? Formatting.GREEN : Formatting.RED;
		return Text.literal(label + ": " + status).formatted(color);
	}

	@Override
	public void close() {
		Config.saveConfigWithErrorHandling();
		if (client != null) {
			client.setScreen(parent);
		}
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);

		context.drawCenteredTextWithShadow(textRenderer,
				Text.literal("LiveMIDI Settings").formatted(Formatting.BOLD, Formatting.AQUA),
				width / 2, 10, 0xFFFFFF);

		int separatorY = 22;
		context.fill(width / 2 - 100, separatorY, width / 2 + 100, separatorY + 1, 0x60FFFFFF);

		for (SectionInfo section : sections) {
			context.drawCenteredTextWithShadow(textRenderer,
					Text.literal(section.title).formatted(Formatting.BOLD, Formatting.GOLD),
					width / 2, section.y, 0xFFAA00);
		}
	}
}
