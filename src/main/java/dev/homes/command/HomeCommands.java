package dev.homes.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.homes.HomesMod;
import dev.homes.data.HomeRecord;
import dev.homes.data.HomeStore;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class HomeCommands {
	private static final int LIST_PAGE_SIZE = 20;

	private HomeCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("homes")
					.executes(context -> openHomeList(context, HomeListScope.ALL))
					.then(Commands.argument("page", IntegerArgumentType.integer(1))
							.executes(context -> listHomes(
									context,
									IntegerArgumentType.getInteger(context, "page"),
									HomeListScope.ALL)))
					.then(Commands.literal("mine")
							.executes(context -> openHomeList(context, HomeListScope.MINE))
							.then(Commands.argument("page", IntegerArgumentType.integer(1))
									.executes(context -> listHomes(
											context,
											IntegerArgumentType.getInteger(context, "page"),
											HomeListScope.MINE))))
					.then(Commands.literal("shared")
							.executes(context -> openHomeList(context, HomeListScope.SHARED))
							.then(Commands.argument("page", IntegerArgumentType.integer(1))
									.executes(context -> listHomes(
											context,
											IntegerArgumentType.getInteger(context, "page"),
											HomeListScope.SHARED))))
					.then(Commands.literal("share")
							.then(Commands.argument("name", StringArgumentType.string())
									.executes(context -> openHomeActionDialog(
											context,
											StringArgumentType.getString(context, "name"),
											HomeAction.SHARE))))
					.then(Commands.literal("rename")
							.then(Commands.argument("name", StringArgumentType.string())
									.executes(context -> openHomeActionDialog(
											context,
											StringArgumentType.getString(context, "name"),
											HomeAction.RENAME))))
					.then(Commands.literal("remove")
							.then(Commands.argument("name", StringArgumentType.string())
									.executes(context -> openHomeActionDialog(
											context,
											StringArgumentType.getString(context, "name"),
											HomeAction.REMOVE)))));

			dispatcher.register(Commands.literal("homeshares")
					.then(Commands.argument("name", StringArgumentType.string())
							.executes(context -> listShares(
									context,
									StringArgumentType.getString(context, "name"),
									1))
							.then(Commands.argument("page", IntegerArgumentType.integer(1))
									.executes(context -> listShares(
											context,
											StringArgumentType.getString(context, "name"),
											IntegerArgumentType.getInteger(context, "page"))))));

			dispatcher.register(Commands.literal("sethome")
					.then(Commands.argument("name", StringArgumentType.string())
							.executes(context -> saveHome(context, StringArgumentType.getString(context, "name")))));

			dispatcher.register(Commands.literal("home")
					.then(Commands.argument("name", StringArgumentType.string())
							.executes(context -> teleportHome(context, StringArgumentType.getString(context, "name"))))
					.then(Commands.literal("shared")
							.then(Commands.argument("owner", StringArgumentType.word())
									.then(Commands.argument("name", StringArgumentType.string())
											.executes(context -> teleportSharedHome(
													context,
													StringArgumentType.getString(context, "owner"),
													StringArgumentType.getString(context, "name")))))));

			dispatcher.register(Commands.literal("delhome")
					.then(Commands.argument("name", StringArgumentType.string())
							.executes(context -> deleteHome(context, StringArgumentType.getString(context, "name")))));

			dispatcher.register(Commands.literal("renamehome")
					.then(Commands.argument("old_name", StringArgumentType.string())
							.then(Commands.argument("new_name", StringArgumentType.string())
									.executes(context -> renameHome(
											context,
											StringArgumentType.getString(context, "old_name"),
											StringArgumentType.getString(context, "new_name"))))));

			dispatcher.register(Commands.literal("sharehome")
					.then(Commands.argument("name", StringArgumentType.string())
							.then(Commands.argument("player", EntityArgument.player())
									.executes(context -> shareHome(
											context,
											StringArgumentType.getString(context, "name"),
											EntityArgument.getPlayer(context, "player"))))));

			dispatcher.register(Commands.literal("unsharehome")
					.then(Commands.argument("name", StringArgumentType.string())
							.then(Commands.argument("player", StringArgumentType.word())
									.executes(context -> unshareHome(
											context,
											StringArgumentType.getString(context, "name"),
											StringArgumentType.getString(context, "player"))))));
		});
	}

	private static int openHomeList(
			CommandContext<CommandSourceStack> context,
			HomeListScope scope
	) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		List<HomeRecord> homes = visibleHomes(player, scope);
		String title = switch (scope) {
			case ALL -> "Homes";
			case MINE -> "My Homes";
			case SHARED -> "Shared Homes";
		};
		String emptyMessage = switch (scope) {
			case ALL -> "No homes saved or shared with you.";
			case MINE -> "You have no saved homes.";
			case SHARED -> "No homes have been shared with you.";
		};
		HomeDialogs.openHomeList(player, homes, title, emptyMessage);
		return 1;
	}

	private static int listHomes(
			CommandContext<CommandSourceStack> context,
			int requestedPage,
			HomeListScope scope
	)
			throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		List<HomeRecord> homes = visibleHomes(player, scope);
		if (homes.isEmpty()) {
			String message = scope == HomeListScope.SHARED
					? "No homes have been shared with you."
					: scope == HomeListScope.MINE
							? "You have no saved homes."
							: "No homes saved or shared with you.";
			context.getSource().sendSuccess(
					() -> Component.literal(message), false);
			return 1;
		}

		int pageCount = (homes.size() + LIST_PAGE_SIZE - 1) / LIST_PAGE_SIZE;
		int page = Math.min(requestedPage, pageCount);
		int start = (page - 1) * LIST_PAGE_SIZE;
		int end = Math.min(start + LIST_PAGE_SIZE, homes.size());
		String heading = switch (scope) {
			case ALL -> "Homes available to you";
			case MINE -> "My homes";
			case SHARED -> "Shared homes";
		};
		context.getSource().sendSuccess(
				() -> Component.literal(heading + " (page " + page + " of " + pageCount + "):"), false);

		for (HomeRecord home : homes.subList(start, end)) {
			boolean owned = home.getOwnerId().equals(player.getUUID());
			String label = owned
					? home.getName()
					: home.getName() + " (shared by " + home.getOwnerName() + ")";
			MutableComponent line = Component.literal("- " + label + " ")
					.append(actionLink(
							"Teleport",
							teleportCommand(player.getUUID(), home),
							true,
							ChatFormatting.GREEN,
							"Teleport to " + home.getName()));
			if (owned) {
				line.append(Component.literal(" "))
						.append(actionLink(
								"Share",
								shareCommand(home),
								false,
								ChatFormatting.AQUA,
								"Click to enter the player name, then send the command"));
				line.append(Component.literal(" "))
						.append(actionLink(
								"Rename",
								renameCommand(home),
								false,
								ChatFormatting.YELLOW,
								"Click to enter the new name, then send the command"));
				line.append(Component.literal(" "))
						.append(actionLink(
								"Remove",
								removeCommand(home),
								false,
								ChatFormatting.RED,
								"Click to prepare deletion, then press Enter in chat to confirm"));
			}
			context.getSource().sendSuccess(() -> line, false);
		}
		return end - start;
	}

	private static List<HomeRecord> visibleHomes(ServerPlayer player, HomeListScope scope) {
		return HomeStore.forPlayer(player).visibleTo(player.getUUID()).stream()
				.filter(home -> switch (scope) {
					case ALL -> true;
					case MINE -> home.getOwnerId().equals(player.getUUID());
					case SHARED -> !home.getOwnerId().equals(player.getUUID());
				})
				.toList();
	}

	private static int openHomeActionDialog(
			CommandContext<CommandSourceStack> context,
			String name,
			HomeAction action
	) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		if (!validName(context.getSource(), name)) {
			return 0;
		}
		HomeRecord home = HomeStore.forPlayer(player)
				.findOwned(player.getUUID(), name)
				.orElse(null);
		if (home == null) {
			context.getSource().sendFailure(Component.literal("Home not found: " + name));
			return 0;
		}

		switch (action) {
			case SHARE -> HomeDialogs.openShareDialog(player, home);
			case RENAME -> HomeDialogs.openRenameDialog(player, home);
			case REMOVE -> HomeDialogs.openRemoveDialog(player, home);
		}
		return 1;
	}

	static Component actionLink(
			String label,
			String command,
			boolean runCommand,
			ChatFormatting color,
			String tooltip
	) {
		ClickEvent clickEvent = runCommand
				? new ClickEvent.RunCommand(command)
				: new ClickEvent.SuggestCommand(command);
		return Component.literal("[" + label + "]")
				.withStyle(style -> style
						.withColor(color)
						.withUnderlined(true)
						.withClickEvent(clickEvent)
						.withHoverEvent(new HoverEvent.ShowText(Component.literal(tooltip))));
	}

	static String teleportCommand(UUID viewerId, HomeRecord home) {
		return home.getOwnerId().equals(viewerId)
				? "/home \"" + home.getName() + "\""
				: "/home shared " + home.getOwnerName() + " \"" + home.getName() + "\"";
	}

	static String shareCommand(HomeRecord home) {
		return "/sharehome \"" + home.getName() + "\" ";
	}

	static String renameCommand(HomeRecord home) {
		return "/renamehome \"" + home.getName() + "\" ";
	}

	static String removeCommand(HomeRecord home) {
		return "/delhome \"" + home.getName() + "\"";
	}

	static String actionDialogCommand(String action, HomeRecord home) {
		return "/homes " + action + " \"" + home.getName() + "\"";
	}

	private static int listShares(
			CommandContext<CommandSourceStack> context,
			String name,
			int requestedPage
	) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		if (!validName(context.getSource(), name)) {
			return 0;
		}
		HomeRecord home = HomeStore.forPlayer(player)
				.findOwned(player.getUUID(), name)
				.orElse(null);
		if (home == null) {
			context.getSource().sendFailure(Component.literal("Home not found: " + name));
			return 0;
		}

		List<String> sharedPlayers = home.getSharedPlayers().values().stream()
				.sorted(String.CASE_INSENSITIVE_ORDER)
				.toList();
		if (sharedPlayers.isEmpty()) {
			context.getSource().sendSuccess(
					() -> Component.literal("No players have access to " + home.getName() + "."), false);
			return 1;
		}

		int pageCount = (sharedPlayers.size() + LIST_PAGE_SIZE - 1) / LIST_PAGE_SIZE;
		int page = Math.min(requestedPage, pageCount);
		int start = (page - 1) * LIST_PAGE_SIZE;
		int end = Math.min(start + LIST_PAGE_SIZE, sharedPlayers.size());
		context.getSource().sendSuccess(
				() -> Component.literal("Players with access to " + home.getName()
						+ " (page " + page + " of " + pageCount + "):"),
				false);
		for (String sharedPlayer : sharedPlayers.subList(start, end)) {
			context.getSource().sendSuccess(() -> Component.literal("- " + sharedPlayer), false);
		}
		return end - start;
	}

	private static int saveHome(CommandContext<CommandSourceStack> context, String name)
			throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		if (!validName(context.getSource(), name)) {
			return 0;
		}
		try {
			HomeStore.forPlayer(player).saveHome(player, name);
			context.getSource().sendSuccess(() -> Component.literal("Saved home: " + name), false);
			return 1;
		} catch (IOException exception) {
			HomesMod.LOGGER.error("Could not save home data for {}", player.getGameProfile().name(), exception);
			context.getSource().sendFailure(Component.literal("The homes data could not be saved. No change was made."));
			return 0;
		}
	}

	private static int teleportHome(CommandContext<CommandSourceStack> context, String name)
			throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		if (!validName(context.getSource(), name)) {
			return 0;
		}
		HomeRecord home = HomeStore.forPlayer(player)
				.findOwned(player.getUUID(), name)
				.orElse(null);
		if (home == null) {
			context.getSource().sendFailure(Component.literal("Home not found: " + name));
			return 0;
		}
		return teleport(player, home);
	}

	private static int teleportSharedHome(
			CommandContext<CommandSourceStack> context,
			String ownerName,
			String name
	) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		if (!validName(context.getSource(), name)) {
			return 0;
		}

		List<HomeRecord> matches = HomeStore.forPlayer(player).visibleTo(player.getUUID()).stream()
				.filter(home -> !home.getOwnerId().equals(player.getUUID()))
				.filter(home -> home.isSharedWith(player.getUUID()))
				.filter(home -> home.getOwnerName().equalsIgnoreCase(ownerName))
				.filter(home -> home.getNormalizedName().equals(HomeRecord.normalizeName(name)))
				.toList();
		if (matches.isEmpty()) {
			context.getSource().sendFailure(
					Component.literal("Shared home not found: " + ownerName + "'s " + name));
			return 0;
		}
		if (matches.size() > 1) {
			context.getSource().sendFailure(
					Component.literal("More than one shared home matches that owner and name."));
			return 0;
		}
		return teleport(player, matches.get(0));
	}

	private static int deleteHome(CommandContext<CommandSourceStack> context, String name)
			throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		if (!validName(context.getSource(), name)) {
			return 0;
		}
		try {
			if (!HomeStore.forPlayer(player).deleteHome(player.getUUID(), name)) {
				context.getSource().sendFailure(Component.literal("Home not found: " + name));
				return 0;
			}
			context.getSource().sendSuccess(() -> Component.literal("Deleted home: " + name), false);
			return 1;
		} catch (IOException exception) {
			HomesMod.LOGGER.error("Could not delete home data for {}", player.getGameProfile().name(), exception);
			context.getSource().sendFailure(Component.literal("The homes data could not be saved. No change was made."));
			return 0;
		}
	}

	private static int renameHome(
			CommandContext<CommandSourceStack> context,
			String oldName,
			String newName
	) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		if (!validName(context.getSource(), oldName) || !validName(context.getSource(), newName)) {
			return 0;
		}
		try {
			HomeStore.RenameResult result = HomeStore.forPlayer(player)
					.renameHome(player.getUUID(), oldName, newName);
			if (result == HomeStore.RenameResult.HOME_NOT_FOUND) {
				context.getSource().sendFailure(Component.literal("Home not found: " + oldName));
				return 0;
			}
			if (result == HomeStore.RenameResult.NAME_IN_USE) {
				context.getSource().sendFailure(Component.literal("A home already uses that name: " + newName));
				return 0;
			}
			context.getSource().sendSuccess(() -> Component.literal(
					"Renamed home " + oldName + " to " + newName + "."), false);
			return 1;
		} catch (IOException exception) {
			HomesMod.LOGGER.error("Could not rename home {} for {}", oldName, player.getGameProfile().name(), exception);
			context.getSource().sendFailure(Component.literal("The homes data could not be saved. No change was made."));
			return 0;
		}
	}

	private static int shareHome(
			CommandContext<CommandSourceStack> context,
			String name,
			ServerPlayer target
	) throws CommandSyntaxException {
		ServerPlayer owner = context.getSource().getPlayerOrException();
		if (!validName(context.getSource(), name)) {
			return 0;
		}
		if (owner.getUUID().equals(target.getUUID())) {
			context.getSource().sendFailure(Component.literal("You cannot share a home with yourself."));
			return 0;
		}
		HomeStore store = HomeStore.forPlayer(owner);
		if (store.findOwned(owner.getUUID(), name).isEmpty()) {
			context.getSource().sendFailure(Component.literal("Home not found: " + name));
			return 0;
		}
		try {
			if (!store.shareHome(owner.getUUID(), name, target.getUUID(), target.getGameProfile().name())) {
				context.getSource().sendFailure(
						Component.literal("That home is already shared with this player."));
				return 0;
			}
			context.getSource().sendSuccess(() -> Component.literal(
					"Shared " + name + " with " + target.getGameProfile().name() + "."), false);
			return 1;
		} catch (IOException exception) {
			HomesMod.LOGGER.error("Could not share home {} for {}", name, owner.getGameProfile().name(), exception);
			context.getSource().sendFailure(Component.literal("The homes data could not be saved. No change was made."));
			return 0;
		}
	}

	private static int unshareHome(
			CommandContext<CommandSourceStack> context,
			String name,
			String targetName
	) throws CommandSyntaxException {
		ServerPlayer owner = context.getSource().getPlayerOrException();
		if (!validName(context.getSource(), name)) {
			return 0;
		}
		HomeStore store = HomeStore.forPlayer(owner);
		if (store.findOwned(owner.getUUID(), name).isEmpty()) {
			context.getSource().sendFailure(Component.literal("Home not found: " + name));
			return 0;
		}
		try {
			if (!store.revokeShare(owner.getUUID(), name, targetName)) {
				context.getSource().sendFailure(Component.literal("That home is not shared with this player."));
				return 0;
			}
			context.getSource().sendSuccess(() -> Component.literal(
					"Revoked " + targetName + "'s access to " + name + "."), false);
			return 1;
		} catch (IOException exception) {
			HomesMod.LOGGER.error("Could not revoke home share {} for {}", name, owner.getGameProfile().name(), exception);
			context.getSource().sendFailure(Component.literal("The homes data could not be saved. No change was made."));
			return 0;
		}
	}

	public static int teleport(ServerPlayer player, HomeRecord home) {
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			HomesMod.LOGGER.error("Cannot teleport {} because their level has no server",
					player.getGameProfile().name());
			player.sendSystemMessage(Component.literal("Teleport failed."));
			return 0;
		}
		Identifier location = Identifier.parse(home.getDimensionId());
		ResourceKey<Level> dimensionKey = ResourceKey.create(Registries.DIMENSION, location);
		ServerLevel destination = server.getLevel(dimensionKey);
		if (destination == null) {
			player.sendSystemMessage(Component.literal("The saved home dimension is not available."));
			return 0;
		}

		boolean teleported = player.teleportTo(
				destination,
				home.getX(),
				home.getY(),
				home.getZ(),
				Set.<Relative>of(),
				home.getYaw(),
				home.getPitch(),
				false
		);
		if (!teleported) {
			player.sendSystemMessage(Component.literal("Teleport failed."));
			return 0;
		}
		player.sendSystemMessage(Component.literal("Teleported to " + home.getName() + "."));
		return 1;
	}

	private static boolean validName(CommandSourceStack source, String name) {
		try {
			HomeRecord.normalizeName(name);
			return true;
		} catch (IllegalArgumentException exception) {
			source.sendFailure(Component.literal(
					"Home names must be 1-32 characters and contain only letters, numbers, spaces, underscores, or hyphens."));
			return false;
		}
	}

	private enum HomeListScope {
		ALL,
		MINE,
		SHARED
	}

	private enum HomeAction {
		SHARE,
		RENAME,
		REMOVE
	}
}
