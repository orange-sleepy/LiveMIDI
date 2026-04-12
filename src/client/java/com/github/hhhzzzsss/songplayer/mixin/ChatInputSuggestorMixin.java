package com.github.hhhzzzsss.songplayer.mixin;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.orangeness.livemidi.client.command.LiveMidiCommandSuggestions;

import java.util.concurrent.CompletableFuture;

@Mixin(ChatInputSuggestor.class)
public class ChatInputSuggestorMixin {
	@Shadow
	CompletableFuture<Suggestions> pendingSuggestions;

	@Shadow
	private static int getStartOfCurrentWord(String input) {
		return 0;
	}

	@Shadow
	public void show(boolean narrateFirstSuggestion) {
	}

	@Shadow
	final TextFieldWidget textField;

	public ChatInputSuggestorMixin() {
		textField = null;
	}

	@Inject(at = @At("TAIL"), method = "refresh()V")
	private void onRefresh(CallbackInfo ci) {
		String text = this.textField.getText();
		int cursor = this.textField.getCursor();
		String prefix = text.substring(0, cursor);
		if (!prefix.startsWith("!")) {
			return;
		}

		int wordStart = getStartOfCurrentWord(prefix);
		CompletableFuture<Suggestions> suggestions;
		try {
			suggestions = LiveMidiCommandSuggestions.suggest(prefix, new SuggestionsBuilder(prefix, wordStart));
		} catch (Throwable ignored) {
			suggestions = null;
		}
		if (suggestions != null) {
			this.pendingSuggestions = suggestions;
			this.show(true);
		}
	}
}
