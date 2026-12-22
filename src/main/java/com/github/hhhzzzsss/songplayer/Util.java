package com.github.hhhzzzsss.songplayer;

import static com.github.hhhzzzsss.songplayer.SongPlayer.MC;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class Util {

    // IO

    public static void createDirectoriesSilently(Path path) {
        try {
            Files.createDirectories(path);
        }
        catch (IOException e) {}
    }

    public static Path resolveWithIOException(Path path, String other) throws IOException {
        try {
            return path.resolve(other);
        }
        catch (InvalidPathException e) {
            throw new IOException(e.getMessage());
        }
    }

    public static class LimitedSizeInputStream extends InputStream {
        private final InputStream original;
        private final long maxSize;
        private long total;

        public LimitedSizeInputStream(InputStream original, long maxSize) {
            this.original = original;
            this.maxSize = maxSize;
        }

        @Override
        public int read() throws IOException {
            int i = original.read();
            if (i>=0) incrementCounter(1);
            return i;
        }

        @Override
        public int read(byte b[]) throws IOException {
            return read(b, 0, b.length);
        }

        @Override
        public int read(byte b[], int off, int len) throws IOException {
            int i = original.read(b, off, len);
            if (i>=0) incrementCounter(i);
            return i;
        }

        private void incrementCounter(int size) throws IOException {
            total += size;
            if (total>maxSize) throw new IOException("Input stream exceeded maximum size of " + maxSize + " bytes");
        }
    }

    // Time

    public static String formatTime(long milliseconds) {
        long temp = Math.abs(milliseconds);
        temp /= 1000;
        long seconds = temp % 60;
        temp /= 60;
        long minutes = temp % 60;
        temp /= 60;
        long hours = temp;
        StringBuilder sb = new StringBuilder();
        if (milliseconds < 0) {
            sb.append("-");
        }
        if (hours > 0) {
            sb.append(String.format("%d:", hours));
            sb.append(String.format("%02d:", minutes));
        } else {
            sb.append(String.format("%d:", minutes));
        }
        sb.append(String.format("%02d", seconds));
        return sb.toString();
    }

    public static Pattern timePattern = Pattern.compile("(?:(\\d+):)?(\\d+):(\\d+)");
    private static final Pattern secondsPattern = Pattern.compile("(\\d+(?:\\.\\d+)?)s?");
    public static long parseTime(String timeStr) throws IOException {
        String s = timeStr.trim();
        Matcher matcher = timePattern.matcher(s);
        if (matcher.matches()) {
            long time = 0;
            String hourString = matcher.group(1);
            String minuteString = matcher.group(2);
            String secondString = matcher.group(3);
            if (hourString != null) {
                time += Long.parseLong(hourString) * 60L * 60L * 1000L;
            }
            time += Long.parseLong(minuteString) * 60L * 1000L;
            time += Math.round(Double.parseDouble(secondString) * 1000.0);
            return time;
        }
        Matcher secMatcher = secondsPattern.matcher(s);
        if (secMatcher.matches()) {
            return Math.round(Double.parseDouble(secMatcher.group(1)) * 1000.0);
        }
        throw new IOException("Invalid time pattern");
    }

    // Command Suggestions

    public static CompletableFuture<Suggestions> giveSongSuggestions(String arg, SuggestionsBuilder suggestionsBuilder) {
        // The suggestions replace the whole argument (song names contain spaces)
        String input = suggestionsBuilder.getInput();
        SuggestionsBuilder builder = suggestionsBuilder.createOffset(Math.max(0, input.length() - arg.length()));
        java.util.LinkedHashSet<String> results = new java.util.LinkedHashSet<>();

        // Browsing folders: what starts with what was typed
        int lastSlash = arg.lastIndexOf("/");
        String dirString = lastSlash >= 0 ? arg.substring(0, lastSlash + 1) : "";
        try {
            Path dir = resolveWithIOException(SongPlayer.SONG_DIR, dirString);
            try (Stream<Path> files = Files.list(dir)) {
                String lowerArg = arg.toLowerCase(java.util.Locale.ROOT);
                files.map(path -> dirString + path.getFileName().toString() + (Files.isDirectory(path) ? "/" : ""))
                        .filter(str -> str.toLowerCase(java.util.Locale.ROOT).startsWith(lowerArg))
                        .sorted()
                        .forEach(results::add);
            }
        } catch (IOException ignored) {
        }

        // Searching: every song whose name contains (approximately) what was typed, best first
        if (!arg.isBlank() && lastSlash < 0) {
            for (com.github.hhhzzzsss.songplayer.song.SongSearch.Candidate c : com.github.hhhzzzsss.songplayer.song.SongSearch.search(arg, 30)) {
                results.add(c.relativeName);
            }
        }

        // Nothing typed yet: list everything. Otherwise keep the list short (best matches first).
        if (arg.isBlank() && lastSlash < 0) {
            for (com.github.hhhzzzsss.songplayer.song.SongSearch.Candidate c : com.github.hhhzzzsss.songplayer.song.SongSearch.listAll()) {
                results.add(c.relativeName);
            }
        }
        int limit = arg.isBlank() ? Integer.MAX_VALUE : 40;
        int count = 0;
        for (String r : results) {
            if (count++ >= limit) break;
            builder.suggest(r);
        }
        return builder.buildFuture();
    }

    /** Shows a list of songs (names inside the songs folder), each one clickable to put the command in the chat box. */
    public static void showClickableSongs(String header, java.util.List<String> names, String command) {
        showChatMessage(header);
        for (String name : names) {
            String full = Config.getConfig().prefix + command + " " + name;
            showChatMessage(Component.literal("  ").append(Component.literal(name).setStyle(Style.EMPTY
                    .withColor(net.minecraft.ChatFormatting.DARK_AQUA)
                    .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, full))
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.literal("Click, then press Enter: " + full))))));
        }
    }

    /** Shows every song of the songs folder, each one clickable to put the command in the chat box. */
    public static void showAllSongs(String command) {
        java.util.List<com.github.hhhzzzsss.songplayer.song.SongSearch.Candidate> all = com.github.hhhzzzsss.songplayer.song.SongSearch.listAll();
        if (all.isEmpty()) {
            showChatMessage("§cNo songs found in the songs folder");
            return;
        }
        showChatMessage("§6" + all.size() + " songs, click one (or type part of a name to search):");
        for (com.github.hhhzzzsss.songplayer.song.SongSearch.Candidate c : all) {
            String full = Config.getConfig().prefix + command + " " + c.relativeName;
            showChatMessage(Component.literal("  ").append(Component.literal(c.relativeName).setStyle(Style.EMPTY
                    .withColor(net.minecraft.ChatFormatting.DARK_AQUA)
                    .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, full))
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.literal("Click, then press Enter: " + full))))));
        }
    }

    /** Shows the songs matching a search, each one clickable to put the command in the chat box. */
    public static void showSongChoices(String query, java.util.List<com.github.hhhzzzsss.songplayer.song.SongSearch.Candidate> candidates, String command) {
        showChatMessage("§6Several songs match §3\"" + query + "\"§6, click one:");
        for (com.github.hhhzzzsss.songplayer.song.SongSearch.Candidate c : candidates) {
            String full = Config.getConfig().prefix + command + " " + c.relativeName;
            showChatMessage(Component.literal("  ").append(Component.literal(c.relativeName).setStyle(Style.EMPTY
                    .withColor(net.minecraft.ChatFormatting.DARK_AQUA)
                    .withUnderlined(true)
                    .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, full))
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.literal("Click, then press Enter: " + full))))));
        }
    }

    public static CompletableFuture<Suggestions> givePlaylistSuggestions(SuggestionsBuilder suggestionsBuilder) {
        if (!Files.exists(SongPlayer.PLAYLISTS_DIR)) return null;
        try {
            return SharedSuggestionProvider.suggest(
                    Files.list(SongPlayer.PLAYLISTS_DIR)
                            .filter(Files::isDirectory)
                            .map(Path::getFileName)
                            .map(Path::toString),
                    suggestionsBuilder);
        } catch (IOException e) {
            return null;
        }
    }

    public static CompletableFuture<Suggestions> giveSongDirectorySuggestions(String arg, SuggestionsBuilder suggestionsBuilder) {
        int lastSlash = arg.lastIndexOf("/");
        String dirString;
        Path dir = SongPlayer.SONG_DIR;
        if (lastSlash >= 0) {
            dirString = arg.substring(0, lastSlash+1);
            try {
                dir = resolveWithIOException(dir, dirString);
            }
            catch (IOException e) {
                return null;
            }
        }
        else {
            dirString = "";
        }

        Stream<Path> songFiles;
        try {
            songFiles = Files.list(dir);
        } catch (IOException e) {
            return null;
        }

        int clipStart;
        if (arg.contains(" ")) {
            clipStart = arg.lastIndexOf(" ") + 1;
        }
        else {
            clipStart = 0;
        }

        Stream<String> suggestions = songFiles
                .filter(Files::isDirectory)
                .map(path -> dirString + path.getFileName().toString() + "/")
                .filter(str -> str.startsWith(arg))
                .map(str -> str.substring(clipStart));
        return SharedSuggestionProvider.suggest(suggestions, suggestionsBuilder);
    }

    // Component

    public static MutableComponent getStyledText(String str, Style style) {
        MutableComponent text = MutableComponent.create(new LiteralContents(str));
        text.setStyle(style);
        return text;
    }

    public static void setItemName(ItemStack stack, Component text) {
        stack.setHoverName(text);
    }

    public static void setItemLore(ItemStack stack, Component... loreLines) {
        net.minecraft.nbt.ListTag lore = new net.minecraft.nbt.ListTag();
        for (Component line : loreLines) {
            lore.add(net.minecraft.nbt.StringTag.valueOf(Component.Serializer.toJson(line)));
        }
        stack.getOrCreateTagElement("display").put("Lore", lore);
    }

    public static MutableComponent joinTexts(MutableComponent base, Component... children) {
        if (base == null) {
            base = Component.empty();
        }
        for (Component child : children) {
            base.append(child);
        }
        return base;
    }

    // Server and World

    public static String getWorldName() {
        return MC.level.dimension().location().toString();
    }

    public static String getServerIdentifier() {
        if (MC.isLocalServer()) return "local;" + MC.getSingleplayerServer().getWorldPath(LevelResource.ROOT).getParent().getFileName().toString();
        else return "remote;" + MC.getCurrentServer().ip;
    }

    // Chat
    public static void showChatMessage(String message) {
        MC.player.displayClientMessage(Component.literal(message), false);
    }

    public static void showChatMessage(Component text) {
        MC.player.displayClientMessage(text, false);
    }

    public static void sendChatMessage(String message) {
        MC.player.chatSigned(message, null);
    }

    public static void sendCommand(String command) {
        if (!MC.player.commandUnsigned(command)) {
            MC.player.commandSigned(command, null);
        }
    }

}
