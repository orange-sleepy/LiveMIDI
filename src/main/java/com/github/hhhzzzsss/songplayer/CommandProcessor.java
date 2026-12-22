package com.github.hhhzzzsss.songplayer;

import net.minecraft.network.chat.TextComponent;

import com.github.hhhzzzsss.songplayer.item.SongItemCreatorThread;
import com.github.hhhzzzsss.songplayer.item.SongItemUtils;
import com.github.hhhzzzsss.songplayer.playing.ProgressDisplay;
import com.github.hhhzzzsss.songplayer.playing.SongHandler;
import com.github.hhhzzzsss.songplayer.playing.Stage;
import com.github.hhhzzzsss.songplayer.song.Note;
import com.github.hhhzzzsss.songplayer.song.Playlist;
import com.github.hhhzzzsss.songplayer.song.Song;
import com.github.hhhzzzsss.songplayer.song.RenderSettings;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.*;
import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.github.hhhzzzsss.songplayer.SongPlayer.MC;

public class CommandProcessor {
	public static ArrayList<Command> commands = new ArrayList<>();
	public static HashMap<String, Command> commandMap = new HashMap<>();
	public static ArrayList<String> commandCompletions = new ArrayList<>();

	public static void initCommands() {
		commands.add(new helpCommand());
		commands.add(new setPrefixCommand());
		commands.add(new playCommand());
		commands.add(new pauseCommand());
		commands.add(new resumeCommand());
		commands.add(new stopCommand());
		commands.add(new skipCommand());
		commands.add(new gotoCommand());
		commands.add(new loopCommand());
		commands.add(new statusCommand());
		commands.add(new queueCommand());
		commands.add(new songsCommand());
		commands.add(new playlistCommand());
		commands.add(new setCreativeCommandCommand());
		commands.add(new setSurvivalCommandCommand());
		commands.add(new useEssentialsCommandsCommand());
		commands.add(new useVanillaCommandsCommand());
		commands.add(new toggleFakePlayerCommand());
		commands.add(new setStageTypeCommand());
		commands.add(new breakSpeedCommand());
		commands.add(new placeSpeedCommand());
		commands.add(new toggleMovementCommand());
		commands.add(new setVelocityThresholdCommand());
		commands.add(new setMaxSimultaneousNotesCommand());
		commands.add(new songInfoCommand());
		commands.add(new midiDevicesCommand());
		commands.add(new liveMidiCommand());
		commands.add(new settingsCommand());
		commands.add(new packetLimitCommand());
		commands.add(new replayCommand());
		commands.add(new favoriteCommand());
		commands.add(new favoritesCommand());
		commands.add(new historyCommand());
		commands.add(new randomCommand());
		commands.add(new transposeCommand());
		commands.add(new speedCommand());
		commands.add(new channelCommand());
		commands.add(new toggleAutoCleanupCommand());
		commands.add(new cleanupLastStageCommand());
		commands.add(new announcementCommand());
		commands.add(new toggleSurvivalOnlyCommand());
		commands.add(new toggleFlightNoclipCommand());
		commands.add(new songItemCommand());
		commands.add(new testSongCommand());

		for (Command command : commands) {
			commandMap.put(command.getName().toLowerCase(Locale.ROOT), command);
			commandCompletions.add(command.getName());
			for (String alias : command.getAliases()) {
				commandMap.put(alias.toLowerCase(Locale.ROOT), command);
				commandCompletions.add(alias);
			}
		}
	}

	// returns true if it is a command and should be cancelled
	public static boolean processChatMessage(String message) {
		if (message.startsWith(Config.getConfig().prefix)) {
			String[] parts = message.substring(Config.getConfig().prefix.length()).split(" ", 2);
			String name = parts.length>0 ? parts[0] : "";
			String args = parts.length>1 ? parts[1] : "";
			Command c = commandMap.get(name.toLowerCase(Locale.ROOT));
			if (c == null) {
				Util.showChatMessage("§cUnrecognized command");
			} else {
				try {
					boolean success = c.processCommand(args);
					if (!success) {
						if (c.getSyntax().length == 0) {
							Util.showChatMessage("§cSyntax: " + Config.getConfig().prefix + c.getName());
						}
						else if (c.getSyntax().length == 1) {
							Util.showChatMessage("§cSyntax: " + Config.getConfig().prefix + c.getName() + " " + c.getSyntax()[0]);
						}
						else {
							Util.showChatMessage("§cSyntax:");
							for (String syntax : c.getSyntax()) {
								Util.showChatMessage("§c    " + Config.getConfig().prefix + c.getName() + " " + syntax);
							}
						}
					}
				}
				catch (Throwable e) {
					e.printStackTrace();
					Util.showChatMessage("§cAn error occurred while running this command: §4" + e.getMessage());
				}
			}
			return true;
		} else {
			return false;
		}
	}

	private static abstract class Command {
		public abstract String getName();
		public abstract String[] getSyntax();
		public abstract String getDescription();
		public abstract boolean processCommand(String args);
		public String[] getAliases() {
			return new String[0];
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return null;
		}
	}

	private static class helpCommand extends Command {
		public String getName() {
			return "help";
		}
		public String[] getSyntax() {
			return new String[]{"[command]"};
		}
		public String getDescription() {
			return "Lists commands or explains command";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				StringBuilder helpMessage = new StringBuilder("§6Commands -");
				for (Command c : commands) {
					helpMessage.append(" " + Config.getConfig().prefix + c.getName());
				}
				Util.showChatMessage(helpMessage.toString());
			}
			else {
				if (commandMap.containsKey(args.toLowerCase(Locale.ROOT))) {
					Command c = commandMap.get(args.toLowerCase(Locale.ROOT));
					Util.showChatMessage("§6------------------------------");
					Util.showChatMessage("§6Help: §3" + c.getName());
					Util.showChatMessage("§6Description: §3" + c.getDescription());
					if (c.getSyntax().length == 0) {
						Util.showChatMessage("§6Usage: §3" + Config.getConfig().prefix + c.getName());
					}
					else if (c.getSyntax().length == 1) {
						Util.showChatMessage("§6Usage: §3" + Config.getConfig().prefix + c.getName() + " " + c.getSyntax()[0]);
					} else {
						Util.showChatMessage("§6Usage:");
						for (String syntax : c.getSyntax()) {
							Util.showChatMessage("    §3" + Config.getConfig().prefix + c.getName() + " " + syntax);
						}
					}
					if (c.getAliases().length > 0) {
						Util.showChatMessage("§6Aliases: §3" + String.join(", ", c.getAliases()));
					}
					Util.showChatMessage("§6------------------------------");
				} else {
					Util.showChatMessage("§cCommand not recognized: " + args);
				}
			}
			return true;
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return SharedSuggestionProvider.suggest(commandCompletions, suggestionsBuilder);
		}
	}

	private static class setPrefixCommand extends Command {
		public String getName() {
			return "setPrefix";
		}
		public String[] getAliases() {
			return new String[]{"prefix"};
		}
		public String[] getSyntax() {
			return new String[]{"<prefix>"};
		}
		public String getDescription() {
			return "Sets the command prefix used by SongPlayer";
		}
		public boolean processCommand(String args) {
			if (args.contains(" ")) {
				Util.showChatMessage("§cPrefix cannot contain a space");
				return true;
			}
			else if (args.startsWith("/")) {
				Util.showChatMessage("§cPrefix cannot start with a /");
				return true;
			}
			else if (args.length() > 0) {
				Config.getConfig().prefix = args;
				Util.showChatMessage("§6Set prefix to " + args);
				Config.saveConfigWithErrorHandling();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class playCommand extends Command {
		public String getName() {
			return "play";
		}
		public String[] getSyntax() {
			return new String[]{"<song or url>"};
		}
		public String getDescription() {
			return "Plays a song";
		}
		public boolean processCommand(String args) {
			if (args.length() > 0) {
				if (Config.getConfig().survivalOnly && SongPlayer.MC.gameMode.getPlayerMode() != GameType.SURVIVAL) {
					Util.showChatMessage("§cTo play in survival only mode, you must be in survival mode to start with.");
					return true;
				}

				SongHandler.getInstance().loadSong(args);
				return true;
			}
			else {
				// Nothing to search for: list all the songs
				Util.showAllSongs("play");
				return true;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return Util.giveSongSuggestions(args, suggestionsBuilder);
		}
	}

	private static class pauseCommand extends Command {
		public String getName() {
			return "pause";
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Pauses the current song, or resumes it if already paused";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				SongHandler.getInstance().togglePause();
				return true;
			} else {
				return false;
			}
		}
	}

	private static class resumeCommand extends Command {
		public String getName() {
			return "resume";
		}
		public String[] getAliases() {
			return new String[]{"unpause"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Resumes the current paused song";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				SongHandler.getInstance().resumeSong();
				return true;
			} else {
				return false;
			}
		}
	}

	private static class stopCommand extends Command {
		public String getName() {
			return "stop";
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Stops playing";
		}
		public boolean processCommand(String args) {
			if (SongHandler.getInstance().isIdle()) {
				Util.showChatMessage("§6No song is currently playing");
				return true;
			}
			if (args.length() == 0) {
				if (SongHandler.getInstance().cleaningUp) {
					SongHandler.getInstance().restoreStateAndReset();
					Util.showChatMessage("§6Stopped cleanup");
				} else if (Config.getConfig().autoCleanup && SongHandler.getInstance().originalBlocks.size() != 0) {
					SongHandler.getInstance().partialResetAndCleanup();
					Util.showChatMessage("§6Stopped playing and switched to cleanup");
				} else {
					SongHandler.getInstance().restoreStateAndReset();
					Util.showChatMessage("§6Stopped playing");
				}
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class skipCommand extends Command {
		public String getName() {
			return "skip";
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Skips current song";
		}
		public boolean processCommand(String args) {
			if (SongHandler.getInstance().currentSong == null) {
				Util.showChatMessage("§6No song is currently playing");
				return true;
			}
			if (args.length() == 0) {
				String skippedName = SongHandler.getInstance().currentSong.name;
				SongHandler.getInstance().currentSong = null;
				SongHandler.getInstance().userPaused = false;
				Util.showChatMessage("§6Skipped §3" + skippedName);
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class gotoCommand extends Command {
		public String getName() {
			return "goto";
		}
		public String[] getSyntax() {
			return new String[]{"<mm:ss | seconds | +offset | -offset>"};
		}
		public String getDescription() {
			return "Goes to a specific time in the song (e.g. 1:30, 90, +15, -10)";
		}
		public boolean processCommand(String args) {
			Song song = SongHandler.getInstance().currentSong;
			if (song == null) {
				Util.showChatMessage("§6No song is currently playing");
				return true;
			}
			if (com.github.hhhzzzsss.songplayer.playing.LiveMidi.isLiveSong(song)) {
				Util.showChatMessage("§cCannot seek during live MIDI");
				return true;
			}

			String trimmed = args.trim();
			if (!trimmed.isEmpty()) {
				try {
					long time;
					if (trimmed.startsWith("+") || trimmed.startsWith("-")) {
						long delta = Util.parseTime(trimmed.substring(1));
						long base = Math.min(song.time, song.length);
						time = trimmed.startsWith("-") ? base - delta : base + delta;
					} else {
						time = Util.parseTime(trimmed);
					}
					time = Math.max(0L, Math.min(song.length, time));
					song.setTime(time);
					SongHandler.getInstance().refreshProgressDisplay();
					Util.showChatMessage("§6Set song time to §3" + Util.formatTime(time));
					return true;
				} catch (IOException e) {
					Util.showChatMessage("§cNot a valid time stamp");
					return false;
				}
			}
			else {
				return false;
			}
		}
	}

	private static class loopCommand extends Command {
		public String getName() {
			return "loop";
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Toggles song looping";
		}
		public boolean processCommand(String args) {
			if (SongHandler.getInstance().currentSong == null) {
				Util.showChatMessage("§6No song is currently playing");
				return true;
			}

			SongHandler.getInstance().currentSong.looping = !SongHandler.getInstance().currentSong.looping;
			SongHandler.getInstance().currentSong.loopCount = 0;
			if (SongHandler.getInstance().currentSong.looping) {
				Util.showChatMessage("§6Enabled looping");
			}
			else {
				Util.showChatMessage("§6Disabled looping");
			}
			return true;
		}
	}

	private static class statusCommand extends Command {
		public String getName() {
			return "status";
		}
		public String[] getAliases() {
			return new String[]{"current"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Gets the status of the song that is currently playing";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				if (SongHandler.getInstance().currentSong == null) {
					Util.showChatMessage("§6No song is currently playing");
					return true;
				}
				Song currentSong = SongHandler.getInstance().currentSong;
				long currentTime = Math.min(currentSong.time, currentSong.length);
				long totalTime = currentSong.length;
				String stateLabel = SongHandler.getInstance().userPaused ? "§eCurrently paused" : "§6Currently playing";
				Util.showChatMessage(String.format("%s §3%s §3(%s/%s)", stateLabel, currentSong.name, Util.formatTime(currentTime), Util.formatTime(totalTime)));
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class queueCommand extends Command {
		public String getName() {
			return "queue";
		}
		public String[] getAliases() {
			return new String[]{"showQueue"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Shows the current song queue";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				if (SongHandler.getInstance().currentSong == null && SongHandler.getInstance().songQueue.isEmpty()) {
					Util.showChatMessage("§6No song is currently playing");
					return true;
				}

				Util.showChatMessage("§6------------------------------");
				if (SongHandler.getInstance().currentSong != null) {
					Util.showChatMessage("§6Current song: §3" + SongHandler.getInstance().currentSong.name);
				}
				int index = 0;
				for (Song song : SongHandler.getInstance().songQueue) {
					index++;
					Util.showChatMessage(String.format("§6%d. §3%s", index, song.name));
				}
				Util.showChatMessage("§6------------------------------");
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class songsCommand extends Command {
		public String getName() {
			return "songs";
		}
		public String[] getAliases() {
			return new String[]{"list"};
		}
		public String[] getSyntax() {
			return new String[]{
					"",
					"<subdirectory>"};
		}
		public String getDescription() {
			return "Lists available songs. If an argument is provided, lists all songs in the subdirectory.";
		}
		public boolean processCommand(String args) {
			if (!args.contains(" ")) {
				Path dir;
				if (args.length() == 0) {
					dir = SongPlayer.SONG_DIR;
				}
				else {
					dir = SongPlayer.SONG_DIR.resolve(args);
					if (!Files.isDirectory(dir)) {
						Util.showChatMessage("§cDirectory not found");
						return true;
					}
				}

				List<String> subdirectories = null;
				List<String> songs = null;
				try {
					subdirectories = Files.list(dir)
							.filter(Files::isDirectory)
							.map(Path::getFileName)
							.map(Path::toString)
							.map(str -> str + "/")
							.collect(Collectors.toList());
					songs = Files.list(dir)
							.filter(Files::isRegularFile)
							.map(Path::getFileName)
							.map(Path::toString)
							.collect(Collectors.toList());
				}
				catch (IOException e) {
					Util.showChatMessage("§cError reading folder: §4" + e.getMessage());
					return true;
				}

				if (subdirectories.size() == 0 && songs.size() == 0) {
					Util.showChatMessage("§bNo songs found. You can put midi or nbs files in the §3.minecraft/songs §6folder.");
				}
				else {
					Util.showChatMessage("§6----------------------------------------");
					Util.showChatMessage("§eContents of .minecraft/songs/" + args);
					if (subdirectories.size() > 0) {
						Util.showChatMessage("§6Subdirectories: §3" + String.join(" ", subdirectories));
					}
					if (songs.size() > 0) {
						Util.showChatMessage("§6Songs: §7" + String.join(", ", songs));
					}
					Util.showChatMessage("§6----------------------------------------");
				}
				return true;
			}
			else {
				return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return Util.giveSongDirectorySuggestions(args, suggestionsBuilder);
		}
	}

	private static class playlistCommand extends Command {
		public String getName() {
			return "playlist";
		}
		public String[] getSyntax() {
			return new String[]{
					"play <playlist>",
					"create <playlist>",
					"list [<playlist>]",
					"delete <playlist> <song>",
					"addSong <playlist> <song>",
					"removeSong <playlist> <song>",
					"renameSong <playlist> <index> <new name>",
					"loop",
					"shuffle",
			};
		}
		public String getDescription() {
			return "Configures playlists";
		}
		public boolean processCommand(String args) {
			String[] split = args.split(" ");

			if (split.length < 1) return false;

			try {
				Path playlistDir = null;
				if (split.length >= 2) {
					playlistDir = SongPlayer.PLAYLISTS_DIR.resolve(split[1]);
				}
				switch (split[0].toLowerCase(Locale.ROOT)) {
					case "play": {
						if (split.length != 2) return false;
						if (!Files.exists(playlistDir)) {
							Util.showChatMessage("§cPlaylist does not exist");
							return true;
						}
						SongHandler.getInstance().setPlaylist(playlistDir);
						return true;
					}
					case "create": {
						if (split.length > 2) {
							Util.showChatMessage("§cCannot have spaces in playlist name");
							return true;
						}
						if (split.length != 2) return false;
						Playlist.createPlaylist(split[1]);
						Util.showChatMessage(String.format("§6Created playlist §3%s", split[1]));
						return true;
					}
					case "delete": {
						if (split.length != 2) return false;
						Playlist.deletePlaylist(playlistDir);
						Util.showChatMessage(String.format("§6Deleted playlist §3%s", split[1]));
						return true;
					}
					case "list": {
						if (split.length == 1) {
							if (!Files.exists(SongPlayer.PLAYLISTS_DIR)) return true;
							List<String> playlists = Files.list(SongPlayer.PLAYLISTS_DIR)
									.filter(Files::isDirectory)
									.map(Path::getFileName)
									.map(Path::toString)
									.collect(Collectors.toList());
							if (playlists.size() == 0) {
								Util.showChatMessage("§6No playlists found");
							} else {
								Util.showChatMessage("§6Playlists: §3" + String.join(", ", playlists));
							}
							return true;
						}
						List<String> playlistIndex = Playlist.listSongs(playlistDir);
						Util.showChatMessage("§6------------------------------");
						int index = 0;
						for (String songName : playlistIndex) {
							index++;
							Util.showChatMessage(String.format("§6%d. §3%s", index, songName));
						}
						Util.showChatMessage("§6------------------------------");
						return true;
					}
					case "addsong": {
						if (split.length < 3) return false;
						String location = String.join(" ", Arrays.copyOfRange(split, 2, split.length));
						Playlist.addSong(playlistDir, SongPlayer.SONG_DIR.resolve(location));
						Util.showChatMessage(String.format("§6Added §3%s §6to §3%s", location, split[1]));
						return true;
					}
					case "removesong": {
						if (split.length < 3) return false;
						String location = String.join(" ", Arrays.copyOfRange(split, 2, split.length));
						Playlist.removeSong(playlistDir, location);
						Util.showChatMessage(String.format("§6Removed §3%s §6from §3%s", location, split[1]));
						return true;
					}
					case "renamesong": {
						if (split.length < 4) return false;
						String location = String.join(" ", Arrays.copyOfRange(split, 3, split.length));
						int index = 0;
						try {
							index = Integer.parseInt(split[2]);
						}
						catch (Exception e) {
							Util.showChatMessage(String.format("§cIndex must be an integer"));
							return true;
						}
						String oldName = Playlist.renameSong(playlistDir, index-1, location);
						Util.showChatMessage(String.format("§6Renamed §3%s §6to §3%s", oldName, location));
						return true;
					}
					case "loop": {
						if (split.length != 1) return false;
						Config.getConfig().loopPlaylists = !Config.getConfig().loopPlaylists;
						SongHandler.getInstance().setPlaylistLoop(Config.getConfig().loopPlaylists);
						if (Config.getConfig().loopPlaylists) {
							Util.showChatMessage("§6Enabled playlist looping");
						} else {
							Util.showChatMessage("§6Disabled playlist looping");
						}
						Config.saveConfigWithErrorHandling();
						return true;
					}
					case "shuffle": {
						if (split.length != 1) return false;
						Config.getConfig().shufflePlaylists = !Config.getConfig().shufflePlaylists;
						SongHandler.getInstance().setPlaylistShuffle(Config.getConfig().shufflePlaylists);
						if (Config.getConfig().shufflePlaylists) {
							Util.showChatMessage("§6Enabled playlist shuffling");
						} else {
							Util.showChatMessage("§6Disabled playlist shuffling");
						}
						Config.saveConfigWithErrorHandling();
						return true;
					}
					default: {
						return false;
					}
				}
			}
			catch (IOException e) {
				Util.showChatMessage("§c" + e.getMessage());
				return true;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			String[] split = args.split(" ", -1);
			if (split.length <= 1) {
				return SharedSuggestionProvider.suggest(new String[]{
						"play",
						"create",
						"delete",
						"list",
						"addSong",
						"removeSong",
						"renameSong",
						"loop",
						"shuffle",
				}, suggestionsBuilder);
			}
			switch (split[0].toLowerCase(Locale.ROOT)) {
				case "create":
				case "loop":
				case "shuffle":
				default: {
					return null;
				}
				case "play":
				case "list":
				case "delete": {
					if (split.length == 2) {
						return Util.givePlaylistSuggestions(suggestionsBuilder);
					}
					return null;
				}
				case "addsong": {
					if (split.length == 2) {
						return Util.givePlaylistSuggestions(suggestionsBuilder);
					} else if (split.length >= 3) {
						String location = String.join(" ", Arrays.copyOfRange(split, 2, split.length));
						return Util.giveSongSuggestions(location, suggestionsBuilder);
					}
					return null;
				}
				case "removesong": {
					if (split.length == 2) {
						return Util.givePlaylistSuggestions(suggestionsBuilder);
					} else if (split.length == 3) {
						Path playlistDir = SongPlayer.PLAYLISTS_DIR.resolve(split[1]);
						Stream<Path> playlistFiles = Playlist.getSongFiles(playlistDir);
						if (playlistFiles == null) {
							return null;
						}
						return SharedSuggestionProvider.suggest(
								playlistFiles.map(Path::getFileName)
										.map(Path::toString),
								suggestionsBuilder);
					}
					return null;
				}
				case "renamesong": {
					if (split.length == 2) {
						return Util.givePlaylistSuggestions(suggestionsBuilder);
					} else if (split.length == 3) {
						Path playlistDir = SongPlayer.PLAYLISTS_DIR.resolve(split[1]);
						Stream<Path> playlistFiles = Playlist.getSongFiles(playlistDir);
						if (playlistFiles == null) {
							return null;
						}
						int max = playlistFiles.collect(Collectors.toList()).size();
						Stream<String> suggestions = IntStream.range(1, max+1).mapToObj(Integer::toString);
						return SharedSuggestionProvider.suggest(suggestions, suggestionsBuilder);
					}
					return null;
				}
			}
		}
	}

	private static class setCreativeCommandCommand extends Command {
		public String getName() {
			return "setCreativeCommand";
		}
		public String[] getAliases() {
			return new String[]{"sc"};
		}
		public String[] getSyntax() {
			return new String[]{"<command>"};
		}
		public String getDescription() {
			return "Sets the command used to go into creative mode";
		}
		public boolean processCommand(String args) {
			if (args.length() > 0) {
				if (args.startsWith("/")) {
					Config.getConfig().creativeCommand = args.substring(1);
				} else {
					Config.getConfig().creativeCommand = args;
				}
				Util.showChatMessage("§6Set creative command to §3/" + Config.getConfig().creativeCommand);
				Config.saveConfigWithErrorHandling();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class setSurvivalCommandCommand extends Command {
		public String getName() {
			return "setSurvivalCommand";
		}
		public String[] getAliases() {
			return new String[]{"ss"};
		}
		public String[] getSyntax() {
			return new String[]{"<command>"};
		}
		public String getDescription() {
			return "Sets the command used to go into survival mode";
		}
		public boolean processCommand(String args) {
			if (args.length() > 0) {
				if (args.startsWith("/")) {
					Config.getConfig().survivalCommand = args.substring(1);
				} else {
					Config.getConfig().survivalCommand = args;
				}
				Util.showChatMessage("§6Set survival command to §3/" + Config.getConfig().survivalCommand);
				Config.saveConfigWithErrorHandling();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class useEssentialsCommandsCommand extends Command {
		public String getName() {
			return "useEssentialsCommands";
		}
		public String[] getAliases() {
			return new String[]{"essentials", "useEssentials", "essentialsCommands"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Switches to using essentials gamemode commands";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				Config.getConfig().creativeCommand = "gmc";
				Config.getConfig().survivalCommand = "gms";
				Util.showChatMessage("§6Now using essentials gamemode commands");
				Config.saveConfigWithErrorHandling();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class useVanillaCommandsCommand extends Command {
		public String getName() {
			return "useVanillaCommands";
		}
		public String[] getAliases() {
			return new String[]{"vanilla", "useVanilla", "vanillaCommands"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Switches to using vanilla gamemode commands";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				Config.getConfig().creativeCommand = "gamemode creative";
				Config.getConfig().survivalCommand = "gamemode survival";
				Util.showChatMessage("§6Now using vanilla gamemode commands");
				Config.saveConfigWithErrorHandling();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class toggleFakePlayerCommand extends Command {
		public String getName() {
			return "toggleFakePlayer";
		}
		public String[] getAliases() {
			return new String[]{"fakePlayer", "fp"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Shows a fake player representing your true position when playing songs";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				Config.getConfig().showFakePlayer = !Config.getConfig().showFakePlayer;
				if (Config.getConfig().showFakePlayer) {
					Util.showChatMessage("§6Enabled fake player");
				}
				else {
					Util.showChatMessage("§6Disabled fake player");
				}
				Config.saveConfigWithErrorHandling();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class setStageTypeCommand extends Command {
		public String getName() {
			return "setStageType";
		}
		public String[] getAliases() {
			return new String[]{"setStage", "stageType"};
		}
		public String[] getSyntax() {
			return new String[]{"<DEFAULT | WIDE | SPHERICAL>"};
		}
		public String getDescription() {
			return "Sets the type of noteblock stage to build";
		}
		public boolean processCommand(String args) {
			if (args.length() > 0) {
				try {
					Stage.StageType stageType = Stage.StageType.valueOf(args.toUpperCase(Locale.ROOT));
					Config.getConfig().stageType = stageType;
					Util.showChatMessage("§6Set stage type to §3" + stageType.name());
					Config.saveConfigWithErrorHandling();
				}
				catch (IllegalArgumentException e) {
					Util.showChatMessage("§cInvalid stage type");
				}
				return true;
			}
			else {
				return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			if (!args.contains(" ")) {
				return SharedSuggestionProvider.suggest(Arrays.stream(Stage.StageType.values()).map(Stage.StageType::name), suggestionsBuilder);
			}
			else {
				return null;
			}
		}
	}

	private static class breakSpeedCommand extends Command {
		public String getName() {
			return "breakSpeed";
		}
		public String[] getSyntax() {
			return new String[]{
					"set <speed>",
					"reset"
			};
		}
		public String getDescription() {
			return "Sets the block breaking speed in blocks/sec";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				return false;
			}

			String[] split = args.split(" ");
			switch (split[0].toLowerCase(Locale.ROOT)) {
				case "set":
					if (split.length != 2) return false;
					double speed;
					try {
						speed = Double.parseDouble(split[1]);
					} catch (NumberFormatException e) {
						Util.showChatMessage("§cSpeed must be a number");
						return true;
					}
					if (speed <= 0) {
						Util.showChatMessage("§cSpeed must be greater than 0");
						return true;
					}
					Config.getConfig().breakSpeed = speed;
					Config.saveConfigWithErrorHandling();
					Util.showChatMessage("§6Set block breaking speed to §3" + Config.getConfig().breakSpeed + " §6blocks/sec");
					return true;
				case "reset":
					if (split.length != 1) return false;
					Config.getConfig().breakSpeed = 40;
					Config.saveConfigWithErrorHandling();
					Util.showChatMessage("§6Reset block breaking speed to §3" + Config.getConfig().breakSpeed + " §6blocks/sec");
					return true;
				default:
					return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			String[] split = args.split(" ", -1);
			if (split.length <= 1) {
				return SharedSuggestionProvider.suggest(new String[]{
						"set",
						"reset",
				}, suggestionsBuilder);
			} else {
				return null;
			}
		}
	}

	private static class placeSpeedCommand extends Command {
		public String getName() {
			return "placeSpeed";
		}
		public String[] getSyntax() {
			return new String[]{
					"set <speed>",
					"reset"
			};
		}
		public String getDescription() {
			return "Sets the block placement speed in blocks/sec";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				return false;
			}

			String[] split = args.split(" ");
			switch (split[0].toLowerCase(Locale.ROOT)) {
				case "set":
					if (split.length != 2) return false;
					double speed;
					try {
						speed = Double.parseDouble(split[1]);
					} catch (NumberFormatException e) {
						Util.showChatMessage("§cSpeed must be a number");
						return true;
					}
					if (speed <= 0) {
						Util.showChatMessage("§cSpeed must be greater than 0");
						return true;
					}
					Config.getConfig().placeSpeed = speed;
					Config.saveConfigWithErrorHandling();
					Util.showChatMessage("§6Set block placement speed to §3" + Config.getConfig().placeSpeed + " §6blocks/sec");
					return true;
				case "reset":
					if (split.length != 1) return false;
					Config.getConfig().placeSpeed = 20;
					Config.saveConfigWithErrorHandling();
					Util.showChatMessage("§6Reset block placement speed to §3" + Config.getConfig().placeSpeed + " §6blocks/sec");
					return true;
				default:
					return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			String[] split = args.split(" ", -1);
			if (split.length <= 1) {
				return SharedSuggestionProvider.suggest(new String[]{
						"set",
						"reset",
				}, suggestionsBuilder);
			} else {
				return null;
			}
		}
	}

	private static class toggleMovementCommand extends Command {
		public String getName() {
			return "toggleMovement";
		}
		public String[] getAliases() {
			return new String[]{"movement"};
		}
		public String[] getSyntax() {
			return new String[]{"<swing | rotate | head>"};
		}
		public String getDescription() {
			return "Toggles different types of movements";
		}
		public boolean processCommand(String args) {
			switch (args.toLowerCase(Locale.ROOT)) {
				case "swing":
					Config.getConfig().swing = !Config.getConfig().swing;
					if (Config.getConfig().swing) {
						Util.showChatMessage("§6Enabled arm swinging");
					}
					else {
						Util.showChatMessage("§6Disabled arm swinging");
					}
					Config.saveConfigWithErrorHandling();
					return true;
				case "head":
					Config.getConfig().headMovement = !Config.getConfig().headMovement;
					if (Config.getConfig().headMovement) {
						Util.showChatMessage("§6The server now sees your head movement while playing");
					}
					else {
						Util.showChatMessage("§6The server no longer sees your head movement while playing");
					}
					Config.saveConfigWithErrorHandling();
					return true;
				case "rotate":
					Config.getConfig().rotate = !Config.getConfig().rotate;
					if (Config.getConfig().rotate) {
						Util.showChatMessage("§6Enabled player rotation");
					}
					else {
						Util.showChatMessage("§6Disabled player rotation");
					}
					Config.saveConfigWithErrorHandling();
					return true;
				default:
					return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			if (!args.contains(" ")) {
				return SharedSuggestionProvider.suggest(new String[]{"swing", "rotate", "head"}, suggestionsBuilder);
			}
			else {
				return null;
			}
		}
	}

	private static class midiDevicesCommand extends Command {
		public String getName() {
			return "midiDevices";
		}
		public String[] getAliases() {
			return new String[]{"midiList"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Lists the MIDI devices (keyboards, synths, MIDI interfaces) that can be played live with liveMidi.";
		}
		public boolean processCommand(String args) {
			java.util.List<javax.sound.midi.MidiDevice.Info> inputs = com.github.hhhzzzsss.songplayer.playing.LiveMidi.listInputs();
			if (inputs.isEmpty()) {
				Util.showChatMessage("§cNo MIDI input device found. Plug in your keyboard or synth (USB or MIDI interface), then try again.");
				return true;
			}
			Util.showChatMessage("§6MIDI input devices:");
			for (int i = 0; i < inputs.size(); i++) {
				Util.showChatMessage("§6" + (i + 1) + ". §3" + com.github.hhhzzzsss.songplayer.playing.LiveMidi.deviceSlug(inputs.get(i))
						+ " §7" + com.github.hhhzzzsss.songplayer.playing.LiveMidi.describe(inputs.get(i)));
			}
			Util.showChatMessage("§6Use §3" + Config.getConfig().prefix + "liveMidi <device> [instrument]§6 (press Tab to complete)");
			return true;
		}
	}

	private static class liveMidiCommand extends Command {
		public String getName() {
			return "liveMidi";
		}
		public String[] getAliases() {
			return new String[]{"live"};
		}
		public String[] getSyntax() {
			return new String[]{"", "<device>", "<device> <instrument>", "<instrument>", "transpose <semitones>", "octave <n>", "split <note|off> [instrument]", "sustain <on|off>", "record", "metronome <bpm|off> [beats per bar]"};
		}
		public String getDescription() {
			return "Plays a real MIDI instrument (keyboard, synth) live with noteblocks. Builds the noteblocks for the chosen General MIDI instrument (piano by default, by number 0-127 or by name) and the drums (channel 10), then plays every note you play. Run it again while playing to switch device or instrument. Stop with the stop command.";
		}
		public boolean processCommand(String args) {
			String[] words = args.trim().isEmpty() ? new String[0] : args.trim().split("\\s+");
			if (words.length > 0 && OPTIONS.contains(words[0].toLowerCase(Locale.ROOT))) {
				return handleOption(words);
			}
			LiveMidiArgs parsed = parse(args);
			if (parsed == null) return true; // error already shown

			SongHandler handler = SongHandler.getInstance();
			boolean switching = com.github.hhhzzzsss.songplayer.playing.LiveMidi.isLiveSong(handler.currentSong);
			if (!switching && !handler.isIdle()) {
				Util.showChatMessage("§cStop the current song first");
				return true;
			}
			if (Config.getConfig().survivalOnly) {
				Util.showChatMessage("§cLive MIDI needs to build its own stage, it doesn't work in survival only mode");
				return true;
			}
			Song song;
			try {
				song = com.github.hhhzzzsss.songplayer.playing.LiveMidi.start(parsed.device, parsed.program);
			} catch (Exception e) {
				Util.showChatMessage("§cCould not open the MIDI device: §4" + e.getMessage());
				return true;
			}
			String what = "§3" + com.github.hhhzzzsss.songplayer.playing.LiveMidi.describe(parsed.device) + "§6, instrument §3"
					+ com.github.hhhzzzsss.songplayer.playing.LiveMidi.PROGRAM_NAMES[parsed.program] + " (" + parsed.program + ")";
			if (switching) {
				Util.showChatMessage("§6Switched live MIDI to " + what);
				handler.switchLive(song);
			} else {
				Util.showChatMessage("§6Live MIDI from " + what + "§6. Building the noteblocks, then play! Use §3"
						+ Config.getConfig().prefix + "stop§6 to end.");
				handler.startLive(song);
			}
			return true;
		}

		private static final java.util.List<String> OPTIONS = java.util.List.of("transpose", "octave", "split", "sustain", "record", "metronome");

		private static boolean handleOption(String[] w) {
			String option = w[0].toLowerCase(Locale.ROOT);
			SongHandler handler = SongHandler.getInstance();
			boolean live = com.github.hhhzzzsss.songplayer.playing.LiveMidi.isLiveSong(handler.currentSong);
			switch (option) {
				case "transpose", "octave" -> {
					if (w.length != 2) return false;
					int v;
					try { v = Integer.parseInt(w[1].replace("+", "")); } catch (NumberFormatException e) { return false; }
					if (option.equals("octave")) v *= 12;
					if (v < -48 || v > 48) { Util.showChatMessage("§cTranspose between -48 and 48 semitones (4 octaves)"); return true; }
					com.github.hhhzzzsss.songplayer.playing.LiveMidi.transpose = v;
					Util.showChatMessage("§6Live transpose: §3" + (v > 0 ? "+" : "") + v + "§6 semitones");
				}
				case "sustain" -> {
					if (w.length != 2 || !(w[1].equalsIgnoreCase("on") || w[1].equalsIgnoreCase("off"))) return false;
					com.github.hhhzzzsss.songplayer.playing.LiveMidi.sustain = w[1].equalsIgnoreCase("on");
					Util.showChatMessage("§6Live sustain " + (com.github.hhhzzzsss.songplayer.playing.LiveMidi.sustain ? "§aon§6: held notes (and the sustain pedal) are replayed" : "§coff"));
				}
				case "split" -> {
					if (w.length < 2) return false;
					if (w[1].equalsIgnoreCase("off")) {
						com.github.hhhzzzsss.songplayer.playing.LiveMidi.splitPoint = -1;
						Util.showChatMessage("§6Live split off");
					} else {
						int note = com.github.hhhzzzsss.songplayer.playing.LiveMidi.parseNote(w[1]);
						if (note < 0) { Util.showChatMessage("§cUnknown note §4" + w[1] + "§c (examples: C4, F#3, 60)"); return true; }
						int program = com.github.hhhzzzsss.songplayer.playing.LiveMidi.lowProgram;
						if (w.length >= 3) {
							program = com.github.hhhzzzsss.songplayer.playing.LiveMidi.parseProgram(w[2]);
							if (program < 0) { Util.showChatMessage("§cUnknown instrument §4" + w[2]); return true; }
						}
						com.github.hhhzzzsss.songplayer.playing.LiveMidi.splitPoint = note;
						com.github.hhhzzzsss.songplayer.playing.LiveMidi.lowProgram = program;
						Util.showChatMessage("§6Live split: under §3" + com.github.hhhzzzsss.songplayer.playing.LiveMidi.noteName(note) + "§6 plays §3" + com.github.hhhzzzsss.songplayer.playing.LiveMidi.PROGRAM_NAMES[program]);
					}
					if (live) restartLive(handler);
				}
				case "metronome" -> {
					if (w.length < 2) return false;
					if (w[1].equalsIgnoreCase("off") || w[1].equals("0")) {
						com.github.hhhzzzsss.songplayer.playing.LiveMidi.metronomeBpm = 0;
						Util.showChatMessage("§6Metronome off");
						return true;
					}
					int bpm;
					try { bpm = Integer.parseInt(w[1]); } catch (NumberFormatException e) { return false; }
					if (bpm < 20 || bpm > 400) { Util.showChatMessage("§cTempo between 20 and 400 BPM"); return true; }
					int beats = 4;
					if (w.length >= 3) {
						try { beats = Integer.parseInt(w[2].replaceAll("/.*", "")); } catch (NumberFormatException e) { return false; }
						if (beats < 1 || beats > 16) { Util.showChatMessage("§cBetween 1 and 16 beats per bar"); return true; }
					}
					com.github.hhhzzzsss.songplayer.playing.LiveMidi.metronomeBpm = bpm;
					com.github.hhhzzzsss.songplayer.playing.LiveMidi.metronomeBeatsPerBar = beats;
					Util.showChatMessage("§6Metronome: §3" + bpm + " BPM§6, §3" + beats + "§6 beats per bar");
				}
				case "record" -> {
					if (!com.github.hhhzzzsss.songplayer.playing.LiveMidi.isActive()) { Util.showChatMessage("§cStart live MIDI first"); return true; }
					if (com.github.hhhzzzsss.songplayer.playing.LiveMidi.isRecording()) {
						try {
							java.nio.file.Path saved = com.github.hhhzzzsss.songplayer.playing.LiveMidi.stopRecording();
							Util.showChatMessage("§6Recording saved: §3" + saved + "§6 (play it with §3" + Config.getConfig().prefix + "play " + saved.toString().replace('\\', '/') + "§6)");
						} catch (Exception e) {
							Util.showChatMessage("§cCould not save the recording: §4" + e.getMessage());
						}
					} else {
						com.github.hhhzzzsss.songplayer.playing.LiveMidi.startRecording();
						Util.showChatMessage("§6Recording... use §3" + Config.getConfig().prefix + "liveMidi record§6 again to save it");
					}
				}
				default -> { return false; }
			}
			return true;
		}

		/** Builds the live song again (for example after a split) on the same device and instrument. */
		private static void restartLive(SongHandler handler) {
			javax.sound.midi.MidiDevice.Info info = com.github.hhhzzzsss.songplayer.playing.LiveMidi.getCurrentInfo();
			if (info == null) return;
			try {
				handler.switchLive(com.github.hhhzzzsss.songplayer.playing.LiveMidi.start(info, com.github.hhhzzzsss.songplayer.playing.LiveMidi.getBaseProgram()));
			} catch (Exception e) {
				Util.showChatMessage("§cCould not restart live MIDI: §4" + e.getMessage());
			}
		}

		private static class LiveMidiArgs {
			javax.sound.midi.MidiDevice.Info device;
			int program;
		}

		/** Understands "", "<device>", "<device> <instrument>" and, while live is running, "<instrument>". */
		private static LiveMidiArgs parse(String args) {
			java.util.List<javax.sound.midi.MidiDevice.Info> inputs = com.github.hhhzzzsss.songplayer.playing.LiveMidi.listInputs();
			if (inputs.isEmpty()) {
				Util.showChatMessage("§cNo MIDI input device found. Plug in your keyboard or synth (USB or MIDI interface), then try again.");
				return null;
			}
			javax.sound.midi.MidiDevice.Info current = com.github.hhhzzzsss.songplayer.playing.LiveMidi.getCurrentInfo();
			LiveMidiArgs r = new LiveMidiArgs();
			r.program = current != null ? com.github.hhhzzzsss.songplayer.playing.LiveMidi.getBaseProgram() : 0;
			String[] tokens = args.trim().isEmpty() ? new String[0] : args.trim().split("\\s+");

			String deviceToken = null;
			if (tokens.length >= 2) {
				int program = com.github.hhhzzzsss.songplayer.playing.LiveMidi.parseProgram(tokens[tokens.length - 1]);
				if (program < 0) {
					Util.showChatMessage("§cUnknown instrument \"" + tokens[tokens.length - 1] + "\" (use a number from 0 to 127 or a General MIDI name)");
					return null;
				}
				r.program = program;
				deviceToken = String.join(" ", java.util.Arrays.copyOf(tokens, tokens.length - 1));
			} else if (tokens.length == 1) {
				// One word: a device, or (while live is running) an instrument
				if (com.github.hhhzzzsss.songplayer.playing.LiveMidi.findInput(tokens[0]) != null) {
					deviceToken = tokens[0];
				} else if (current != null && com.github.hhhzzzsss.songplayer.playing.LiveMidi.parseProgram(tokens[0]) >= 0) {
					r.program = com.github.hhhzzzsss.songplayer.playing.LiveMidi.parseProgram(tokens[0]);
					r.device = current;
					return r;
				} else {
					Util.showChatMessage("§cNo MIDI device or instrument matches \"" + tokens[0] + "\". Use §4" + Config.getConfig().prefix + "midiDevices§c to list the devices.");
					return null;
				}
			}

			if (deviceToken == null) {
				if (current != null) {
					r.device = current;
				} else if (inputs.size() == 1) {
					r.device = inputs.get(0);
				} else {
					Util.showChatMessage("§6Several MIDI devices are connected, choose one (press Tab to see them):");
					for (int i = 0; i < inputs.size(); i++) {
						Util.showChatMessage("§6" + (i + 1) + ". §3" + com.github.hhhzzzsss.songplayer.playing.LiveMidi.deviceSlug(inputs.get(i))
								+ " §7" + com.github.hhhzzzsss.songplayer.playing.LiveMidi.describe(inputs.get(i)));
					}
					return null;
				}
			} else {
				r.device = com.github.hhhzzzsss.songplayer.playing.LiveMidi.findInput(deviceToken);
				if (r.device == null) {
					Util.showChatMessage("§cNo MIDI device matches \"" + deviceToken + "\". Use §4" + Config.getConfig().prefix + "midiDevices§c to list them.");
					return null;
				}
			}
			return r;
		}

		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			// Complete the word being typed: first a device (or, while live is running, an instrument), then an instrument
			int wordCount = args.isEmpty() ? 1 : args.split("\\s+", -1).length;
			String word = args.contains(" ") ? args.substring(args.lastIndexOf(' ') + 1) : args;
			SuggestionsBuilder builder = suggestionsBuilder.createOffset(suggestionsBuilder.getInput().length() - word.length());
			String q = com.github.hhhzzzsss.songplayer.playing.LiveMidi.slug(word);
			boolean live = com.github.hhhzzzsss.songplayer.playing.LiveMidi.getCurrentInfo() != null;

			String first = args.trim().isEmpty() ? "" : args.trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
			if (wordCount >= 2 && OPTIONS.contains(first)) {
				java.util.List<String> values = switch (first) {
					case "transpose" -> wordCount == 2 ? java.util.List.of("-12", "-5", "0", "5", "12") : java.util.List.of();
					case "octave" -> wordCount == 2 ? java.util.List.of("-2", "-1", "0", "1", "2") : java.util.List.of();
					case "sustain" -> wordCount == 2 ? java.util.List.of("on", "off") : java.util.List.of();
					case "split" -> wordCount == 2 ? java.util.List.of("off", "C3", "C4", "F3", "G3") : java.util.List.of();
					case "metronome" -> wordCount == 2 ? java.util.List.of("off", "60", "90", "100", "120", "140") : wordCount == 3 ? java.util.List.of("3", "4", "6") : java.util.List.of();
					default -> java.util.List.of();
				};
				if (first.equals("split") && wordCount == 3) {
					for (int i = 0; i < 128; i++) {
						String slug = com.github.hhhzzzsss.songplayer.playing.LiveMidi.slug(com.github.hhhzzzsss.songplayer.playing.LiveMidi.PROGRAM_NAMES[i]);
						if (slug.contains(q)) builder.suggest(slug, new TextComponent("Left hand instrument " + i + ": " + com.github.hhhzzzsss.songplayer.playing.LiveMidi.PROGRAM_NAMES[i]));
					}
				}
				for (String v : values) if (v.toLowerCase(Locale.ROOT).startsWith(word.toLowerCase(Locale.ROOT))) builder.suggest(v);
				return builder.buildFuture();
			}
			if (wordCount == 1) {
				for (String o : OPTIONS) if (o.startsWith(word.toLowerCase(Locale.ROOT))) builder.suggest(o);
				for (javax.sound.midi.MidiDevice.Info info : com.github.hhhzzzsss.songplayer.playing.LiveMidi.listInputs()) {
					String slug = com.github.hhhzzzsss.songplayer.playing.LiveMidi.deviceSlug(info);
					if (slug.contains(q)) {
						builder.suggest(slug, new TextComponent("MIDI device: " + com.github.hhhzzzsss.songplayer.playing.LiveMidi.describe(info)));
					}
				}
			}
			if (wordCount == 2 || (wordCount == 1 && live)) {
				for (int i = 0; i < 128; i++) {
					String slug = com.github.hhhzzzsss.songplayer.playing.LiveMidi.slug(com.github.hhhzzzsss.songplayer.playing.LiveMidi.PROGRAM_NAMES[i]);
					if (slug.contains(q) || Integer.toString(i).equals(word)) {
						builder.suggest(slug, new TextComponent("Instrument " + i + ": " + com.github.hhhzzzsss.songplayer.playing.LiveMidi.PROGRAM_NAMES[i]
								+ " (noteblocks: " + com.github.hhhzzzsss.songplayer.playing.LiveMidi.noteblockInstruments(i) + ")"));
					}
				}
			}
			return builder.buildFuture();
		}
	}

	private static class packetLimitCommand extends Command {
		public String getName() {
			return "setMaxPacketsPerSecond";
		}
		public String[] getAliases() {
			return new String[]{"packetLimit", "maxPackets"};
		}
		public String[] getSyntax() {
			return new String[]{"<packets per second>"};
		}
		public String getDescription() {
			return "Cautious server mode: limits the packets sent per second to play notes, so anti-cheats don't kick you. Each note costs about 2 packets (3-4 with swing/rotate). Notes over the limit are skipped. 0 = no limit.";
		}
		public boolean processCommand(String args) {
			try {
				int v = Integer.parseInt(args.trim());
				if (v < 0 || v > 100000) { Util.showChatMessage("§cBetween 0 (no limit) and 100000"); return true; }
				Config.getConfig().maxPacketsPerSecond = v;
				Config.saveConfigWithErrorHandling();
				Util.showChatMessage(v == 0 ? "§6Packet limit disabled" : "§6Packets limited to §3" + v + "§6 per second (about §3" + v / 2 + "§6 notes per second)");
				return true;
			} catch (NumberFormatException e) {
				return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return SharedSuggestionProvider.suggest(new String[]{"0", "200", "400", "600", "1000"}, suggestionsBuilder);
		}
	}

	private static class favoriteCommand extends Command {
		public String getName() {
			return "favorite";
		}
		public String[] getAliases() {
			return new String[]{"fav"};
		}
		public String[] getSyntax() {
			return new String[]{"", "<song>"};
		}
		public String getDescription() {
			return "Adds the current song (or the given song) to the favorites, or removes it if it already is one.";
		}
		public boolean processCommand(String args) {
			String name;
			if (args.trim().isEmpty()) {
				Song current = SongHandler.getInstance().currentSong;
				name = current == null ? null : com.github.hhhzzzsss.songplayer.song.SongLibrary.nameOf(current.sourcePath);
				if (name == null) {
					Util.showChatMessage("§cNo song from the songs folder is playing. Use §4" + Config.getConfig().prefix + "favorite <song>");
					return true;
				}
			} else {
				com.github.hhhzzzsss.songplayer.song.SongSearch.Result r = com.github.hhhzzzsss.songplayer.song.SongSearch.find(args.trim());
				if (r.match == null) {
					if (r.suggestions.isEmpty()) Util.showChatMessage("§cNo song matches \"" + args.trim() + "\"");
					else Util.showSongChoices(args.trim(), r.suggestions, "favorite");
					return true;
				}
				name = r.match.relativeName;
			}
			boolean now = com.github.hhhzzzsss.songplayer.song.SongLibrary.toggleFavorite(name);
			Util.showChatMessage(now ? "§6Added §3" + name + "§6 to the favorites" : "§6Removed §3" + name + "§6 from the favorites");
			return true;
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return Util.giveSongSuggestions(args, suggestionsBuilder);
		}
	}

	private static class favoritesCommand extends Command {
		public String getName() {
			return "favorites";
		}
		public String[] getAliases() {
			return new String[]{"favs"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Lists the favorite songs (click one to play it).";
		}
		public boolean processCommand(String args) {
			java.util.List<String> favs = new java.util.ArrayList<>(com.github.hhhzzzsss.songplayer.song.SongLibrary.favorites());
			favs.removeIf(n -> !com.github.hhhzzzsss.songplayer.song.SongLibrary.exists(n));
			if (favs.isEmpty()) {
				Util.showChatMessage("§6No favorites yet. Add the current song with §3" + Config.getConfig().prefix + "favorite");
				return true;
			}
			Util.showClickableSongs("§6" + favs.size() + " favorite songs, click one:", favs, "play");
			return true;
		}
	}

	private static class historyCommand extends Command {
		public String getName() {
			return "history";
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Lists the last songs played, most recent first (click one to play it again).";
		}
		public boolean processCommand(String args) {
			java.util.List<String> h = new java.util.ArrayList<>(com.github.hhhzzzsss.songplayer.song.SongLibrary.history());
			h.removeIf(n -> !com.github.hhhzzzsss.songplayer.song.SongLibrary.exists(n));
			if (h.isEmpty()) {
				Util.showChatMessage("§6No songs played yet");
				return true;
			}
			if (h.size() > 20) h = h.subList(0, 20);
			Util.showClickableSongs("§6Last songs played, click one:", h, "play");
			return true;
		}
	}

	private static class randomCommand extends Command {
		public String getName() {
			return "random";
		}
		public String[] getAliases() {
			return new String[]{"shuffle"};
		}
		public String[] getSyntax() {
			return new String[]{"", "favorites"};
		}
		public String getDescription() {
			return "Plays a random song from the songs folder, or from the favorites.";
		}
		public boolean processCommand(String args) {
			java.util.List<String> pool = new java.util.ArrayList<>();
			if (args.trim().toLowerCase(Locale.ROOT).startsWith("fav")) {
				for (String n : com.github.hhhzzzsss.songplayer.song.SongLibrary.favorites()) if (com.github.hhhzzzsss.songplayer.song.SongLibrary.exists(n)) pool.add(n);
				if (pool.isEmpty()) { Util.showChatMessage("§cNo favorites yet"); return true; }
			} else if (args.trim().isEmpty()) {
				for (com.github.hhhzzzsss.songplayer.song.SongSearch.Candidate c : com.github.hhhzzzsss.songplayer.song.SongSearch.listAll()) pool.add(c.relativeName);
				if (pool.isEmpty()) { Util.showChatMessage("§cNo songs found in the songs folder"); return true; }
			} else {
				return false;
			}
			String pick = pool.get(new Random().nextInt(pool.size()));
			SongHandler.getInstance().loadSong(pick);
			return true;
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return SharedSuggestionProvider.suggest(new String[]{"favorites"}, suggestionsBuilder);
		}
	}

	private static class settingsCommand extends Command {
		public String getName() {
			return "settings";
		}
		public String[] getAliases() {
			return new String[]{"render", "options"};
		}
		public String[] getSyntax() {
			return new String[]{"", "<setting>", "<setting> <value>"};
		}
		public String getDescription() {
			return "Shows all the settings (click one to change it) or changes one. Song settings apply to the next song: use replay to hear a change on the current one.";
		}

		private record Setting(String section, String name, String description, boolean isBoolean, int min, int max,
							   java.util.function.Supplier<Integer> get, java.util.function.IntConsumer set, String[] examples) {}

		private static java.util.List<Setting> settings() {
			Config c = Config.getConfig();
			return java.util.List.of(
				new Setting("Songs", "sustain", "long notes replayed until they end", true, 0, 1,
						() -> c.sustain ? 1 : 0, v -> c.sustain = v == 1, null),
				new Setting("Songs", "sustainInterval", "ms between sustain repeats, 0 = automatic", false, 0, 5000,
						() -> c.sustainInterval, v -> c.sustainInterval = v, new String[]{"0", "100", "150", "250", "400"}),
				new Setting("Songs", "octaveFolding", "notes out of range moved by octaves instead of dropped", true, 0, 1,
						() -> c.octaveFolding ? 1 : 0, v -> c.octaveFolding = v == 1, null),
				new Setting("Songs", "extendedDrums", "drum sounds outside the standard kit", true, 0, 1,
						() -> c.extendedDrums ? 1 : 0, v -> c.extendedDrums = v == 1, null),
				new Setting("Songs", "soundLimit", "max sounds at the same time (Minecraft plays 247), 0 = off", false, 0, 10000,
						() -> c.maxSimultaneousNotes, v -> c.maxSimultaneousNotes = v, new String[]{"0", "200", "230", "247"}),
				new Setting("Songs", "velocityThreshold", "quieter notes (0-100) are not played", false, 0, 100,
						() -> c.velocityThreshold, v -> c.velocityThreshold = v, new String[]{"0", "10", "20", "30"}),
				new Setting("Playing", "autoCleanup", "put the original blocks back after a song", true, 0, 1,
						() -> c.autoCleanup ? 1 : 0, v -> c.autoCleanup = v == 1, null),
				new Setting("Playing", "swing", "swing your arm for every note", true, 0, 1,
						() -> c.swing ? 1 : 0, v -> c.swing = v == 1, null),
				new Setting("Playing", "rotate", "look at every noteblock that is played", true, 0, 1,
						() -> c.rotate ? 1 : 0, v -> c.rotate = v == 1, null),
				new Setting("Playing", "headMovement", "the server sees you turn your head while a song plays", true, 0, 1,
						() -> c.headMovement ? 1 : 0, v -> c.headMovement = v == 1, null),
				new Setting("Playing", "fakePlayer", "a copy of you stays on the stage while you move", true, 0, 1,
						() -> c.showFakePlayer ? 1 : 0, v -> c.showFakePlayer = v == 1, null),
				new Setting("Playing", "flightNoclip", "fly through blocks while a song plays", true, 0, 1,
						() -> c.flightNoclip ? 1 : 0, v -> c.flightNoclip = v == 1, null),
				new Setting("Playing", "bossBar", "show song progress in a bossbar instead of the action bar", true, 0, 1,
						() -> c.useBossBar ? 1 : 0, v -> { c.useBossBar = v == 1; ProgressDisplay.getInstance().syncDisplayMode(); }, null),
				new Setting("Servers", "noNbt", "build with plain items and tune by clicking, for servers that block NBT items", true, 0, 1,
						() -> c.noNbt ? 1 : 0, v -> c.noNbt = v == 1, null),
				new Setting("Servers", "packetLimit", "max packets per second for strict anti-cheats, 0 = off", false, 0, 100000,
						() -> c.maxPacketsPerSecond, v -> c.maxPacketsPerSecond = v, new String[]{"0", "200", "400", "600", "1000"})
			);
		}

		private static Setting find(String name) {
			String n = name.toLowerCase(Locale.ROOT);
			if (n.equals("limit")) n = "soundlimit"; // old name
			if (n.equals("usebossbar")) n = "bossbar";
			for (Setting st : settings()) if (st.name().toLowerCase(Locale.ROOT).equals(n)) return st;
			return null;
		}

		private static String display(Setting st) {
			int v = st.get().get();
			if (st.isBoolean()) return v == 1 ? "on" : "off";
			if (v == 0 && st.min() == 0) return st.name().equals("sustainInterval") ? "auto" : "off";
			return Integer.toString(v);
		}

		public boolean processCommand(String args) {
			String[] t = args.trim().isEmpty() ? new String[0] : args.trim().split("\\s+");
			if (t.length == 0) {
				Util.showChatMessage("§6Settings §7(click one to change it, then §3" + Config.getConfig().prefix + "replay§7 to hear song settings)");
				String section = "";
				for (Setting st : settings()) {
					if (!st.section().equals(section)) {
						section = st.section();
						Util.showChatMessage("§6" + section + ":");
					}
					showSetting(st);
				}
				Util.showChatMessage("§7Session: transpose §3" + RenderSettings.transpose + "§7, speed §3" + RenderSettings.speed
						+ "§7, channels §3" + (RenderSettings.channelOverrides.isEmpty() ? "auto" : RenderSettings.channelOverrides.toString()));
				return true;
			}
			Setting st = find(t[0]);
			if (st == null) {
				Util.showChatMessage("§cUnknown setting §4" + t[0] + "§c. Use §4" + Config.getConfig().prefix + "settings§c to see them.");
				return true;
			}
			if (t.length == 1) {
				// Just the name: an on/off setting is switched, a number setting shows its value
				if (!st.isBoolean()) {
					showSetting(st);
					return true;
				}
				t = new String[]{t[0], "toggle"};
			}
			if (t.length != 2) return false;
			String value = t[1].toLowerCase(Locale.ROOT);
			int v;
			if (st.isBoolean()) {
				if (value.equals("on") || value.equals("true") || value.equals("1")) v = 1;
				else if (value.equals("off") || value.equals("false") || value.equals("0")) v = 0;
				else if (value.equals("toggle")) v = 1 - st.get().get();
				else return false;
			} else {
				if (value.equals("off") || value.equals("auto")) v = 0;
				else {
					try { v = Integer.parseInt(value); } catch (NumberFormatException e) { return false; }
				}
				if (v < st.min() || v > st.max()) {
					Util.showChatMessage("§c" + st.name() + " must be between " + st.min() + " and " + st.max());
					return true;
				}
			}
			st.set().accept(v);
			Config.saveConfigWithErrorHandling();
			Util.showChatMessage("§6" + st.name() + " is now §3" + display(st)
					+ (st.section().equals("Songs") ? "§6. Use §3" + Config.getConfig().prefix + "replay§6 to hear it on the current song." : ""));
			return true;
		}

		private static void showSetting(Setting st) {
			String cmd = Config.getConfig().prefix + "settings " + st.name() + " ";
			String value = display(st);
			boolean off = value.equals("off");
			// Clicking a switch flips it, clicking a number puts the command in the chat box
			String clickCommand = st.isBoolean() ? cmd + (off ? "on" : "off") : cmd;
			Util.showChatMessage(new TextComponent("  ")
					.append(new TextComponent(st.name()).setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_AQUA)
							.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, clickCommand))
							.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponent("Click, then press Enter: " + clickCommand)))))
					.append(new TextComponent(" " + value).withStyle(off ? ChatFormatting.RED : ChatFormatting.GREEN))
					.append(new TextComponent("  " + st.description()).withStyle(ChatFormatting.GRAY)));
		}

		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			String[] t = args.split(" ", -1);
			if (t.length <= 1) {
				java.util.List<String> names = new java.util.ArrayList<>();
				for (Setting st : settings()) names.add(st.name());
				return SharedSuggestionProvider.suggest(names, suggestionsBuilder);
			}
			if (t.length == 2) {
				Setting st = find(t[0]);
				if (st == null) return null;
				return SharedSuggestionProvider.suggest(st.isBoolean() ? new String[]{"on", "off"} : st.examples(), suggestionsBuilder);
			}
			return null;
		}
	}

	private static class replayCommand extends Command {
		public String getName() {
			return "replay";
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Loads the current song again with the current settings and continues from the same moment, to compare settings.";
		}
		public boolean processCommand(String args) {
			SongHandler.getInstance().replay();
			return true;
		}
	}

	private static class transposeCommand extends Command {
		public String getName() {
			return "transpose";
		}
		public String[] getSyntax() {
			return new String[]{"<semitones>"};
		}
		public String getDescription() {
			return "Transposes the next songs by a number of semitones (-24 to 24, 12 = one octave up). Lasts until the game is closed. Use replay to apply it to the current song.";
		}
		public boolean processCommand(String args) {
			try {
				int v = Integer.parseInt(args.trim().replace("+", ""));
				if (v < -24 || v > 24) { Util.showChatMessage("§cTranspose between -24 and 24 semitones"); return true; }
				RenderSettings.transpose = v;
				Util.showChatMessage("§6Transpose set to §3" + v + "§6 semitones. Use §3" + Config.getConfig().prefix + "replay§6 to hear it on the current song.");
				return true;
			} catch (NumberFormatException e) {
				return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return SharedSuggestionProvider.suggest(new String[]{"-12", "-5", "-2", "0", "2", "5", "12"}, suggestionsBuilder);
		}
	}

	private static class speedCommand extends Command {
		public String getName() {
			return "speed";
		}
		public String[] getSyntax() {
			return new String[]{"<factor>"};
		}
		public String getDescription() {
			return "Changes the speed of the next songs (0.25 to 4, 1 = normal). Lasts until the game is closed. Use replay to apply it to the current song.";
		}
		public boolean processCommand(String args) {
			try {
				double v = Double.parseDouble(args.trim().replace(",", ".").replace("x", ""));
				if (v < 0.25 || v > 4) { Util.showChatMessage("§cSpeed between 0.25 and 4"); return true; }
				RenderSettings.speed = v;
				Util.showChatMessage("§6Speed set to §3" + v + "§6. Use §3" + Config.getConfig().prefix + "replay§6 to hear it on the current song.");
				return true;
			} catch (NumberFormatException e) {
				return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return SharedSuggestionProvider.suggest(new String[]{"0.5", "0.75", "1", "1.25", "1.5", "2"}, suggestionsBuilder);
		}
	}

	private static class channelCommand extends Command {
		public String getName() {
			return "channel";
		}
		public String[] getSyntax() {
			return new String[]{"", "<1-16> <mute|auto|noteblock instrument>", "reset"};
		}
		public String getDescription() {
			return "Chooses the noteblock instrument of a MIDI channel (track), or mutes it. Channel 10 is the drums. Lasts until the game is closed. Use replay to apply it to the current song.";
		}
		public boolean processCommand(String args) {
			String[] t = args.trim().isEmpty() ? new String[0] : args.trim().split("\\s+");
			if (t.length == 0) {
				Util.showChatMessage(RenderSettings.channelOverrides.isEmpty() ? "§6All channels use the automatic instruments"
						: "§6Channels: §3" + RenderSettings.channelOverrides);
				return true;
			}
			if (t.length == 1 && t[0].equalsIgnoreCase("reset")) {
				RenderSettings.channelOverrides.clear();
				Util.showChatMessage("§6All channels back to automatic instruments");
				return true;
			}
			if (t.length != 2) return false;
			int ch;
			try { ch = Integer.parseInt(t[0]); } catch (NumberFormatException e) { return false; }
			if (ch < 1 || ch > 16) { Util.showChatMessage("§cMIDI channels go from 1 to 16"); return true; }
			String v = t[1].toLowerCase(Locale.ROOT);
			if (v.equals("auto")) {
				RenderSettings.channelOverrides.remove(ch);
			} else if (v.equals("mute")) {
				RenderSettings.channelOverrides.put(ch, "mute");
			} else {
				try {
					com.github.hhhzzzsss.songplayer.song.Instrument.valueOf(v.toUpperCase(Locale.ROOT));
				} catch (IllegalArgumentException e) {
					Util.showChatMessage("§cUnknown noteblock instrument §4" + t[1]);
					return true;
				}
				RenderSettings.channelOverrides.put(ch, v);
			}
			Util.showChatMessage("§6Channel §3" + ch + "§6: §3" + v + "§6. Use §3" + Config.getConfig().prefix + "replay§6 to hear it on the current song.");
			return true;
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			String[] t = args.split(" ", -1);
			if (t.length <= 1) {
				java.util.List<String> list = new java.util.ArrayList<>();
				for (int i = 1; i <= 16; i++) list.add(Integer.toString(i));
				list.add("reset");
				return SharedSuggestionProvider.suggest(list, suggestionsBuilder);
			}
			if (t.length == 2) {
				java.util.List<String> list = new java.util.ArrayList<>(java.util.List.of("mute", "auto"));
				for (com.github.hhhzzzsss.songplayer.song.Instrument i : com.github.hhhzzzsss.songplayer.song.Instrument.values()) list.add(i.name().toLowerCase(Locale.ROOT));
				return SharedSuggestionProvider.suggest(list, suggestionsBuilder);
			}
			return null;
		}
	}

	private static class songInfoCommand extends Command {
		public String getName() {
			return "songInfo";
		}
		public String[] getAliases() {
			return new String[]{"info"};
		}
		public String[] getSyntax() {
			return new String[]{"", "<song>"};
		}
		public String getDescription() {
			return "Shows statistics about a song (length, notes, noteblocks needed, how many sounds ring at the same time and how many notes the limit skips). Without argument it describes the song that is playing.";
		}
		public boolean processCommand(String args) {
			if (args.length() > 0) {
				com.github.hhhzzzsss.songplayer.playing.SongInfo.request(args);
				return true;
			}
			Song current = SongHandler.getInstance().currentSong;
			if (current == null) {
				Util.showChatMessage("§6No song is currently playing. Use §3songInfo <song>§6 to analyze a song.");
				return true;
			}
			com.github.hhhzzzsss.songplayer.playing.SongInfo.show(current, current.originalNoteCount >= 0);
			return true;
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			return Util.giveSongSuggestions(args, suggestionsBuilder);
		}
	}

	private static class setMaxSimultaneousNotesCommand extends Command {
		public String getName() {
			return "setMaxSimultaneousNotes";
		}
		public String[] getAliases() {
			return new String[]{"maxNotes", "noteLimit"};
		}
		public String[] getSyntax() {
			return new String[]{"<max>"};
		}
		public String getDescription() {
			return "Sets the maximum number of sounds allowed to ring at the same time (Minecraft's limit is 247). When a song exceeds it, the most spammed notes are skipped first. Use 0 to disable the limit.";
		}
		public boolean processCommand(String args) {
			if (args.length() > 0) {
				try {
					int max = Integer.parseInt(args.trim());
					if (max < 0 || max > 10000) {
						Util.showChatMessage("§cMax simultaneous notes must be between 0 and 10000");
						return true;
					}
					Config.getConfig().maxSimultaneousNotes = max;
					Util.showChatMessage(max == 0 ? "§6Disabled the simultaneous notes limit" : "§6Set max simultaneous notes to " + max);
					Config.saveConfigWithErrorHandling();
					return true;
				} catch (NumberFormatException e) {
					return false;
				}
			} else {
				return false;
			}
		}
	}

	private static class setVelocityThresholdCommand extends Command {
		public String getName() {
			return "setVelocityThreshold";
		}
		public String[] getAliases() {
			return new String[]{"velocityThreshold", "threshold"};
		}
		public String[] getSyntax() {
			return new String[]{"<threshold>"};
		}
		public String getDescription() {
			return "Sets the minimum velocity below which notes won't be played (applies to midi and nbs). This must be a number from 0 to 100. For song items, the threshold is baked in upon item creation.";
		}
		public boolean processCommand(String args) {
			if (args.length() > 0) {
				try {
					int threshold = Integer.parseInt(args);
					if (threshold < 0 || threshold > 100) {
						Util.showChatMessage("§cVelocity threshold must be a value between 0 and 100");
						return true;
					}
					Config.getConfig().velocityThreshold = threshold;
					Util.showChatMessage("§6Set velocity threshold to " + threshold);
					Config.saveConfigWithErrorHandling();
					return true;
				} catch (NumberFormatException e) {
					return false;
				}
			} else {
				return false;
			}
        }
	}

	private static class toggleAutoCleanupCommand extends Command {
		public String getName() {
			return "toggleAutoCleanup";
		}
		public String[] getAliases() {
			return new String[]{"autoCleanup"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Toggles whether you automatically clean up your stage and restore the original blocks after playing";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				Config.getConfig().autoCleanup = !Config.getConfig().autoCleanup;
				if (Config.getConfig().autoCleanup) {
					Util.showChatMessage("§6Enabled automatic cleanup");
				}
				else {
					Util.showChatMessage("§6Disabled automatic cleanup");
				}
				Config.saveConfigWithErrorHandling();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class cleanupLastStageCommand extends Command {
		public String getName() {
			return "cleanupLastStage";
		}
		public String[] getAliases() {
			return new String[]{};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Cleans up your most recent stage and restores the original blocks";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				Stage lastStage = SongHandler.getInstance().lastStage;
				if (!SongHandler.getInstance().isIdle()) {
					Util.showChatMessage("§cYou cannot start cleanup if you are in the middle of another action");
					return true;
				}
				if (lastStage == null || SongHandler.getInstance().originalBlocks.size() == 0 || !lastStage.serverIdentifier.equals(Util.getServerIdentifier())) {
					Util.showChatMessage("§6There is nothing to clean up");
					return true;
				}
				if (MC.player.position().distanceToSqr(lastStage.getOriginBottomCenter()) > 3*3 || !lastStage.worldName.equals(Util.getWorldName())) {
					String coordStr = String.format(
							"%d %d %d",
							lastStage.position.getX(), lastStage.position.getY(), lastStage.position.getZ()
					);
					Util.showChatMessage("§6You must be within §33 §6blocks of the center of your stage to start cleanup.");
					MutableComponent coordText = Util.joinTexts(null,
							new TextComponent("This is at ").setStyle(Style.EMPTY.withColor(ChatFormatting.GOLD)),
							new TextComponent(coordStr).setStyle(
									Style.EMPTY
											.withColor(ChatFormatting.DARK_AQUA)
											.withUnderlined(true)
											.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, coordStr))
											.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponent("Copy \"" + coordStr + "\"")))
							),
							new TextComponent(" in world ").setStyle(Style.EMPTY.withColor(ChatFormatting.GOLD)),
							new TextComponent(lastStage.worldName).setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_AQUA))
					);
					Util.showChatMessage(coordText);
					return true;
				}

				SongHandler.getInstance().startCleanup();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class announcementCommand extends Command {
		public String getName() {
			return "announcement";
		}
		public String[] getSyntax() {
			return new String[]{
					"enable",
					"disable",
					"getMessage",
					"setMessage <message>",
			};
		}
		public String getDescription() {
			return "Set an announcement message that is sent when you start playing a song. With setMessage, write [name] where the song name should go.";
		}
		public boolean processCommand(String args) {
			String[] split = args.split(" ", 2);
			switch (split[0].toLowerCase(Locale.ROOT)) {
				case "enable":
					if (split.length != 1) return false;
					Config.getConfig().doAnnouncement = true;
					Util.showChatMessage("§6Enabled song announcements");
					Config.saveConfigWithErrorHandling();
					return true;
				case "disable":
					if (split.length != 1) return false;
					Config.getConfig().doAnnouncement = false;
					Util.showChatMessage("§6Disabled song announcements");
					Config.saveConfigWithErrorHandling();
					return true;
				case "getmessage":
					if (split.length != 1) return false;
					Util.showChatMessage("§6Current announcement message is §r" + Config.getConfig().announcementMessage);
					return true;
				case "setmessage":
					if (split.length != 2) return false;
					Config.getConfig().announcementMessage = split[1];
					Util.showChatMessage("§6Set announcement message to §r" + split[1]);
					Config.saveConfigWithErrorHandling();
					return true;
				default:
					return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			if (!args.contains(" ")) {
				return SharedSuggestionProvider.suggest(new String[]{"enable", "disable", "getMessage", "setMessage"}, suggestionsBuilder);
			}
			else {
				return null;
			}
		}
	}

	private static class toggleSurvivalOnlyCommand extends Command {
		public String getName() {
			return "toggleSurvivalOnly";
		}
		public String[] getAliases() {
			return new String[]{"survivalOnly"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Enables or disables survival-only mode, in which automatic noteblock placement is disabled and automatic tuning is done by right-clicking.";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				if (!SongHandler.getInstance().isIdle()) {
					Util.showChatMessage("§cYou cannot change this setting while playing or building");
					return true;
				}

				Config.getConfig().survivalOnly = !Config.getConfig().survivalOnly;
				if (Config.getConfig().survivalOnly) {
					Util.showChatMessage("§6Enabled survival only mode");
				}
				else {
					Util.showChatMessage("§6Disabled survival only mode");
				}
				Config.saveConfigWithErrorHandling();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class toggleFlightNoclipCommand extends Command {
		public String getName() {
			return "toggleFlightNoclip";
		}
		public String[] getAliases() {
			return new String[]{"flightNoclip"};
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Toggles flight noclip. When enabled, your local player can clip through blocks when flying while playing a song.";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				Config.getConfig().flightNoclip = !Config.getConfig().flightNoclip;
				if (Config.getConfig().flightNoclip) {
					Util.showChatMessage("§6Enabled flight noclip");
				}
				else {
					Util.showChatMessage("§6Disabled flight noclip");
				}
				Config.saveConfigWithErrorHandling();
				return true;
			}
			else {
				return false;
			}
		}
	}

	private static class songItemCommand extends Command {
		public String getName() {
			return "songItem";
		}
		public String[] getAliases() {
			return new String[]{"item"};
		}
		public String[] getSyntax() {
			return new String[]{
					"create <song or url>",
					"setSongName <name>",
			};
		}
		public String getDescription() {
			return "Assigns/edits song data for the item in your hand";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				return false;
			}

			if (MC.gameMode.getPlayerMode() != GameType.CREATIVE) {
				Util.showChatMessage("§cYou must be in creative mode to use this command");
				return true;
			}

			ItemStack stack = MC.player.getMainHandItem();

			String[] split = args.split(" ");
			switch (split[0].toLowerCase(Locale.ROOT)) {
				case "create":
					if (split.length < 2) return false;
					String location = String.join(" ", Arrays.copyOfRange(split, 1, split.length));
					try {
						(new SongItemCreatorThread(location)).start();
					} catch (IOException e) {
						Util.showChatMessage("§cError creating song item: §4" + e.getMessage());
					}
					return true;
				case "setsongname":
					if (split.length < 2) return false;

					if (SongItemUtils.isSongItem(stack)) {
						String name = String.join(" ", Arrays.copyOfRange(split, 1, split.length));
						SongItemUtils.updateSongItemTag(stack, (songItemTag) -> songItemTag.putString(SongItemUtils.DISPLAY_NAME_KEY, name));
						SongItemUtils.addSongItemDisplay(stack);
						MC.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
						MC.gameMode.handleCreativeModeItemAdd(MC.player.getItemInHand(InteractionHand.MAIN_HAND), 36 + MC.player.getInventory().selected);
						Util.showChatMessage("§6Set song display name to §3" + name);
						return true;
					} else {
						Util.showChatMessage("§cYou must be holding a song item");
						return true;
					}
				default:
					return false;
			}
		}
		public CompletableFuture<Suggestions> getSuggestions(String args, SuggestionsBuilder suggestionsBuilder) {
			String[] split = args.split(" ", -1);
			if (split.length <= 1) {
				return SharedSuggestionProvider.suggest(new String[]{
						"create",
						"setSongName",
				}, suggestionsBuilder);
			}
			switch (split[0].toLowerCase(Locale.ROOT)) {
				case "create":
					if (split.length >= 2) {
						String location = String.join(" ", Arrays.copyOfRange(split, 1, split.length));
						return Util.giveSongSuggestions(location, suggestionsBuilder);
					}
				case "setsongname":
				default:
					return null;
			}
		}
	}

	private static class testSongCommand extends Command {
		public String getName() {
			return "testSong";
		}
		public String[] getSyntax() {
			return new String[0];
		}
		public String getDescription() {
			return "Creates a song for testing";
		}
		public boolean processCommand(String args) {
			if (args.length() == 0) {
				Song song = new Song("test_song");
				for (int i=0; i<500; i++) {
					song.add(new Note(i, i*50));
				}
				song.length = 500*50;
				SongHandler.getInstance().setSong(song);
				return true;
			}
			else {
				return false;
			}
		}
	}

	public static CompletableFuture<Suggestions> handleSuggestions(String text, SuggestionsBuilder suggestionsBuilder) {
		if (!text.contains(" ")) {
			List<String> names = commandCompletions
					.stream()
					.map((commandName) -> Config.getConfig().prefix+commandName)
					.collect(Collectors.toList());
			return SharedSuggestionProvider.suggest(names, suggestionsBuilder);
		} else {
			String[] split = text.split(" ", 2);
			if (split[0].startsWith(Config.getConfig().prefix)) {
				String commandName = split[0].substring(1).toLowerCase(Locale.ROOT);
				if (commandMap.containsKey(commandName)) {
					return commandMap.get(commandName).getSuggestions(split.length == 1 ? "" : split[1], suggestionsBuilder);
				}
			}
			return null;
		}
	}
}
