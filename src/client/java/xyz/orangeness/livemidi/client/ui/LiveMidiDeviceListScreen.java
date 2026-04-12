package xyz.orangeness.livemidi.client.ui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import xyz.orangeness.livemidi.client.LiveMidiController;

import java.util.List;

public class LiveMidiDeviceListScreen extends Screen {
	private final Screen parent;
	private final LiveMidiController controller = LiveMidiController.getInstance();

	public LiveMidiDeviceListScreen(Screen parent) {
		super(Text.literal("LiveMIDI Devices"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int centerX = width / 2;
		int y = 40;
		List<String> devices = controller.getMidiDeviceManager().getDeviceSummaries();

		if (devices.isEmpty()) {
			addDrawableChild(ButtonWidget.builder(Text.literal("No device found"), button -> {
			}).dimensions(centerX - 100, y, 200, 20).build()).active = false;
			y += 24;
		} else {
			for (int i = 0; i < Math.min(devices.size(), 8); i++) {
				final int index = i;
				addDrawableChild(ButtonWidget.builder(Text.literal(devices.get(i)), button -> {
					controller.selectDevice(index);
					if (client != null) {
						client.setScreen(parent);
					}
				}).dimensions(centerX - 150, y, 300, 20).build());
				y += 24;
			}
		}

		addDrawableChild(ButtonWidget.builder(Text.literal("Back"), button -> close())
				.dimensions(centerX - 100, height - 30, 200, 20)
				.build());
	}

	@Override
	public void close() {
		if (client != null) {
			client.setScreen(parent);
		}
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 15, 0xFFFFFF);
	}
}
