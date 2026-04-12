package com.github.hhhzzzsss.songplayer.mixin;

import com.github.hhhzzzsss.songplayer.Config;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import xyz.orangeness.livemidi.client.playing.LiveSongPlayer;

@Mixin(PlayerEntity.class)
public class PlayerEntityMixin {
	@Redirect(method = "tick()V", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/PlayerEntity;noClip:Z"))
	private void redirectNoClip(PlayerEntity instance, boolean value) {
		if (Config.getConfig().flightNoclip && LiveSongPlayer.getInstance().isSessionActive()) {
			instance.noClip = instance.getAbilities().flying;
		} else {
			instance.noClip = value;
		}
	}
}
