package com.github.hhhzzzsss.songplayer.item;

import net.minecraft.network.chat.TextComponent;

import com.github.hhhzzzsss.songplayer.Util;
import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import net.minecraft.client.gui.components.MultiLineLabel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.Arrays;

public class SongItemConfirmationScreen extends Screen {
    private ItemStack stack;
    private SongItemLoaderThread loaderThread;
    private MultiLineLabel unloadedText;
    private MultiLineLabel loadedText;
    private boolean loaded = false;

    private static final Component CONFIRM = new TextComponent("Play");
    private static final Component CANCEL = new TextComponent("Cancel");

    public SongItemConfirmationScreen(ItemStack stack) throws IOException, IllegalArgumentException {
        super(new TextComponent("Use song item"));
        this.stack = stack;
        this.loaderThread = new SongItemLoaderThread(stack);
        this.loaderThread.start();
    }

    @Override
    protected void init() {
        super.init();
        String unloadedMessage = "§7Loading song...";
        this.unloadedText = MultiLineLabel.create(this.font, new TextComponent(unloadedMessage));
    }

    private void addButtons(int y) {
        int centerX = this.width / 2;

        this.addRenderableWidget(new Button(centerX - 105, y, 100, 20, CONFIRM, button -> {
            SongHandler.getInstance().loadSong(loaderThread);
            this.minecraft.setScreen(null);
        }));

        this.addRenderableWidget(new Button(centerX + 5, y, 100, 20, CANCEL, button -> {
            this.minecraft.setScreen(null);
        }));
    }

    @Override
    public void render(PoseStack context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        drawCenteredString(context, this.font, this.title, this.width / 2, 40, 0xFFFFFF);

        if (!loaderThread.isAlive()) {
            if (loaderThread.exception != null) {
                Util.showChatMessage("§cError loading song item: §4" + loaderThread.exception.getMessage());
                this.minecraft.setScreen(null);
                return;
            }
            else if (loadedText == null) {
                String[] loadedMessages = {
                        "§3" + loaderThread.song.name,
                        String.format("§7Max notes per second: %s%d", getNumberColor(loaderThread.maxNotesPerSecond), loaderThread.maxNotesPerSecond),
                        String.format("§7Avg notes per second: %s%.2f", getNumberColor(loaderThread.avgNotesPerSecond), loaderThread.avgNotesPerSecond),
                };
                Component[] messageList = Arrays.stream(loadedMessages).map(TextComponent::new).toArray(Component[]::new);
                this.loadedText = MultiLineLabel.create(this.font, messageList);

                int loadedTextHeight = this.loadedText.getLineCount() * this.font.lineHeight;
                addButtons(60 + loadedTextHeight + 12);

                loaded = true;
            }
        }

        if (loaded) {
            loadedText.renderCentered(context, this.width / 2, 60, 9, 0xFFFFFF);
        }
        else {
            unloadedText.renderCentered(context, this.width / 2, 60, 9, 0xFFFFFF);
        }
    }

    public String getNumberColor(double number) {
        if (number < 50) {
            return "§a";
        }
        else if (number < 100) {
            return "§e";
        }
        else if (number < 300) {
            return "§6";
        }
        else if (number < 600) {
            return "§c";
        }
        else {
            return "§4";
        }

    }
}
