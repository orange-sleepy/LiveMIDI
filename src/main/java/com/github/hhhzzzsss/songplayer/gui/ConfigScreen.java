package com.github.hhhzzzsss.songplayer.gui;

import net.minecraft.network.chat.TextComponent;

import com.github.hhhzzzsss.songplayer.Config;
import com.github.hhhzzzsss.songplayer.playing.ProgressDisplay;
import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** The settings screen, opened from Mod Menu. */
public class ConfigScreen extends Screen {
    private static final int COLUMN_WIDTH = 150;
    private static final int ROW_HEIGHT = 21; // fits the screen at GUI scale 4 on 1080p (270 pixels high)

    private final Screen parent;
    private final List<Label> labels = new ArrayList<>();
    // 1.19.2 widgets have no built-in tooltip, so the screen draws them
    private final Map<AbstractWidget, Component> tooltips = new LinkedHashMap<>();

    private record Label(String text, int x, int y) {}

    public ConfigScreen(Screen parent) {
        super(new TextComponent("LiveMIDI settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        labels.clear();
        tooltips.clear();
        Config c = Config.getConfig();
        int left = width / 2 - COLUMN_WIDTH - 5;
        int right = width / 2 + 5;
        int y = 26;

        labels.add(new Label("§6Song rendering", left, y - 12));
        toggle(left, y, "Octave folding", c.octaveFolding, v -> c.octaveFolding = v,
                "Notes out of the range of every noteblock instrument are moved by octaves instead of being dropped");
        toggle(right, y, "Extended drums", c.extendedDrums, v -> c.extendedDrums = v,
                "Drum sounds outside the standard General MIDI kit are played too");
        y += ROW_HEIGHT;
        toggle(left, y, "Sustain", c.sustain, v -> c.sustain = v,
                "Noteblock sounds are short: long notes are replayed until they are released");
        number(right, y, "Sustain gap (ms)", c.sustainInterval, 0, 5000, v -> c.sustainInterval = v,
                "Time between the repeats of a held note. 0 = automatic (just before the sound ends)");
        y += ROW_HEIGHT;
        number(left, y, "Sound limit", c.maxSimultaneousNotes, 0, 10000, v -> c.maxSimultaneousNotes = v,
                "Minecraft can only play 247 sounds at once. Over this, the most spammed notes are slowed down. 0 = no limit");
        number(right, y, "Min velocity", c.velocityThreshold, 0, 100, v -> c.velocityThreshold = v,
                "Notes quieter than this (0-100) are not played");

        y += ROW_HEIGHT + 11;
        labels.add(new Label("§6Playing", left, y - 12));
        CycleButton<Stage.StageType> stageType = CycleButton.builder((Stage.StageType t) -> new TextComponent(t.name().toLowerCase()))
                .withValues(Stage.StageType.values())
                .withInitialValue(c.stageType)
                .create(0, 0, COLUMN_WIDTH, 20, new TextComponent("Stage"), (button, value) -> c.stageType = value);
        place(stageType, left, y, "Shape of the noteblock stage. Wide and spherical hold more noteblocks");
        toggle(right, y, "Auto cleanup", c.autoCleanup, v -> c.autoCleanup = v,
                "Puts the original blocks back after a song");
        y += ROW_HEIGHT;
        toggle(left, y, "Swing arm", c.swing, v -> c.swing = v, "Swings your arm for every note");
        toggle(right, y, "Rotate", c.rotate, v -> c.rotate = v, "Looks at every noteblock that is played");
        y += ROW_HEIGHT;
        toggle(left, y, "Fake player", c.showFakePlayer, v -> c.showFakePlayer = v,
                "Shows a copy of you standing on the stage while you move around");
        toggle(right, y, "Flight noclip", c.flightNoclip, v -> c.flightNoclip = v,
                "Lets you fly through blocks while a song plays");
        y += ROW_HEIGHT;
        toggle(left, y, "Head movement", c.headMovement, v -> c.headMovement = v,
                "Off: the server never sees you turn your head while a song plays, only the stage position is sent");
        toggle(right, y, "Bossbar", c.useBossBar, v -> { c.useBossBar = v; ProgressDisplay.getInstance().syncDisplayMode(); },
                "Shows song progress in a bossbar at the top of the screen instead of above the hotbar");
        y += ROW_HEIGHT;
        toggle(left, y, "No NBT build", c.noNbt, v -> c.noNbt = v,
                "For servers that refuse items with NBT: the stage is built with plain blocks (the block under each noteblock sets its instrument) and every noteblock is tuned by clicking. Slower, and the stage holds fewer noteblocks");

        y += ROW_HEIGHT + 11;
        labels.add(new Label("§6Servers", left, y - 12));
        number(left, y, "Packets / second", c.maxPacketsPerSecond, 0, 100000, v -> c.maxPacketsPerSecond = v,
                "Cautious mode for strict anti-cheats: each note costs about 2 packets, notes over the limit are skipped. 0 = no limit");
        toggle(right, y, "Survival only", c.survivalOnly, v -> c.survivalOnly = v,
                "Plays on a stage you built yourself in survival, without switching game mode");

        addRenderableWidget(new Button(width / 2 - 100, height - 28, 200, 20, CommonComponents.GUI_DONE, b -> onClose()));
    }

    private void toggle(int x, int y, String name, boolean value, Consumer<Boolean> setter, String tooltip) {
        CycleButton<Boolean> button = CycleButton.onOffBuilder(value).create(0, 0, COLUMN_WIDTH, 20, new TextComponent(name), (b, v) -> setter.accept(v));
        place(button, x, y, tooltip);
    }

    private void number(int x, int y, String name, int value, int min, int max, IntConsumer setter, String tooltip) {
        int boxWidth = 50;
        // Keep the label left of the box: cut it if the font makes it too wide
        String label = name;
        int available = COLUMN_WIDTH - boxWidth - 6;
        while (font.width(label) > available && label.length() > 3) {
            label = label.substring(0, label.length() - (label.endsWith("...") ? 4 : 1)) + "...";
        }
        labels.add(new Label(label, x, y + 6));
        EditBox box = new EditBox(font, x + COLUMN_WIDTH - boxWidth, y, boxWidth, 20, new TextComponent(name));
        box.setMaxLength(6);
        box.setValue(Integer.toString(value));
        box.setResponder(text -> {
            try {
                int v = Integer.parseInt(text.trim());
                if (v >= min && v <= max) setter.accept(v);
            } catch (NumberFormatException ignored) {
            }
        });
        tooltips.put(box, new TextComponent(tooltip + " (" + min + "-" + max + ")"));
        addRenderableWidget(box);
    }

    private void place(AbstractWidget widget, int x, int y, String tooltip) {
        widget.x = x;
        widget.y = y;
        widget.setWidth(COLUMN_WIDTH);
        tooltips.put(widget, new TextComponent(tooltip));
        addRenderableWidget(widget);
    }

    @Override
    public void render(PoseStack context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
        drawCenteredString(context, font, title, width / 2, 8, 0xFFFFFF);
        for (Label label : labels) {
            drawString(context, font, label.text(), label.x(), label.y(), 0xFFFFFF);
        }
        for (Map.Entry<AbstractWidget, Component> entry : tooltips.entrySet()) {
            if (entry.getKey().isMouseOver(mouseX, mouseY)) {
                renderTooltip(context, font.split(entry.getValue(), 200), mouseX, mouseY);
                break;
            }
        }
    }

    @Override
    public void onClose() {
        Config.saveConfigWithErrorHandling();
        minecraft.setScreen(parent);
    }
}
