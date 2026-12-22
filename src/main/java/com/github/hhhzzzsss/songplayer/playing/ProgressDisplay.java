package com.github.hhhzzzsss.songplayer.playing;

import net.minecraft.network.chat.TextComponent;

import com.github.hhhzzzsss.songplayer.SongPlayer;
import com.github.hhhzzzsss.songplayer.Config;
import com.github.hhhzzzsss.songplayer.mixin.BossHealthOverlayAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.BossEvent;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;

import java.util.Objects;

public class ProgressDisplay {
    private static final UUID BOSSBAR_ID = UUID.nameUUIDFromBytes("songplayer:progress".getBytes(StandardCharsets.UTF_8));
    private static ProgressDisplay instance = null;
    public static ProgressDisplay getInstance() {
        if (instance == null) {
            instance = new ProgressDisplay();
        }
        return instance;
    }
    private ProgressDisplay() {}

    public MutableComponent topText = new TextComponent("");
    public MutableComponent bottomText = new TextComponent("");
    public float progress = 1.0f;
    public BossEvent.BossBarColor barColor = BossEvent.BossBarColor.BLUE;
    public int fade = 0;

    public void setText(MutableComponent bottomText, MutableComponent topText) {
        setText(bottomText, topText, 1.0f, BossEvent.BossBarColor.BLUE);
    }

    public void setText(MutableComponent bottomText, MutableComponent topText, float progress, BossEvent.BossBarColor color) {
        this.bottomText = bottomText;
        this.topText = topText;
        this.progress = Math.max(0.0f, Math.min(1.0f, progress));
        this.barColor = color != null ? color : BossEvent.BossBarColor.BLUE;
        this.fade = 100;
        if (Config.getConfig().useBossBar) {
            updateBossBar();
        } else {
            removeBossBar();
        }
    }

    public void clear() {
        this.fade = 0;
        this.topText = new TextComponent("");
        this.bottomText = new TextComponent("");
        removeBossBar();
    }

    public void syncDisplayMode() {
        if (Config.getConfig().useBossBar && fade > 0) {
            updateBossBar();
        } else {
            removeBossBar();
        }
    }

    private Map<UUID, LerpingBossEvent> getBossEvents() {
        if (SongPlayer.MC.gui == null || SongPlayer.MC.gui.getBossOverlay() == null) {
            return null;
        }
        return ((BossHealthOverlayAccessor) SongPlayer.MC.gui.getBossOverlay()).getSongPlayerEvents();
    }

    private void updateBossBar() {
        Map<UUID, LerpingBossEvent> events = getBossEvents();
        if (events == null) return;
        MutableComponent title = bottomText.copy();
        if (!topText.getString().isEmpty()) {
            title.append(new TextComponent(" | ").withStyle(ChatFormatting.GOLD)).append(topText.copy());
        }
        LerpingBossEvent existing = events.get(BOSSBAR_ID);
        if (existing == null) {
            LerpingBossEvent event = new LerpingBossEvent(
                    BOSSBAR_ID,
                    title,
                    progress,
                    barColor,
                    BossEvent.BossBarOverlay.PROGRESS,
                    false,
                    false,
                    false
            );
            events.put(BOSSBAR_ID, event);
        } else {
            existing.setName(title);
            existing.setProgress(progress);
            existing.setColor(barColor);
        }
    }

    public boolean isBossBarVisible() {
        Map<UUID, LerpingBossEvent> events = getBossEvents();
        return events != null && events.containsKey(BOSSBAR_ID);
    }

    public void removeBossBar() {
        Map<UUID, LerpingBossEvent> events = getBossEvents();
        if (events != null) {
            events.remove(BOSSBAR_ID);
        }
    }

    public void onRenderHUD(PoseStack context, int heldItemTooltipFade) {
        if (fade <= 0 || Config.getConfig().useBossBar) {
            return;
        }

        int bottomTextWidth = SongPlayer.MC.font.width(bottomText);
        int topTextWidth = SongPlayer.MC.font.width(topText);
        int bottomTextX = (SongPlayer.MC.getWindow().getGuiScaledWidth() - bottomTextWidth) / 2;
        int topTextX = (SongPlayer.MC.getWindow().getGuiScaledWidth() - topTextWidth) / 2;
        int bottomTextY = SongPlayer.MC.getWindow().getGuiScaledHeight() - 59;
        if (SongPlayer.MC.gameMode != null && !SongPlayer.MC.gameMode.canHurtPlayer()) {
            bottomTextY += 14;
        }
        if (heldItemTooltipFade > 0) {
            bottomTextY -= 12;
        }
        int topTextY = bottomTextY - 12;

        int opacity = (int)((float)this.fade * 256.0F / 10.0F);
        if (opacity > 255) {
            opacity = 255;
        }

        Objects.requireNonNull(SongPlayer.MC.font);
        GuiComponent.drawString(context, SongPlayer.MC.font, bottomText, bottomTextX, bottomTextY, 16777215 + (opacity << 24));
        GuiComponent.drawString(context, SongPlayer.MC.font, topText, topTextX, topTextY, 16777215 + (opacity << 24));
    }

    public void onTick() {
        if (fade > 0) {
            fade--;
            if (fade == 0) {
                removeBossBar();
            } else if (Config.getConfig().useBossBar) {
                updateBossBar();
            }
        }
    }
}
