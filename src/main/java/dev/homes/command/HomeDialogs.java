package dev.homes.command;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.homes.data.HomeRecord;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

final class HomeDialogs {
	private HomeDialogs() {
	}

	static void openHomeList(
			ServerPlayer player,
			List<HomeRecord> homes,
			String title,
			String emptyMessage
	) {
		Dialog dialog = createDialog(homeListDefinition(homes, player.getUUID(), title, emptyMessage));
		player.openDialog(Holder.direct(dialog));
	}

	static void openShareDialog(ServerPlayer player, HomeRecord home) {
		player.openDialog(Holder.direct(createDialog(shareDialogDefinition(home))));
	}

	static JsonObject shareDialogDefinition(HomeRecord home) {
		return inputDialogDefinition(
				"Share " + home.getName(),
				"Enter the online player's name to share this home with.",
				"player",
				"Player name",
				16,
				"Share",
				"sharehome \"" + home.getName() + "\" $(player)");
	}

	static void openRenameDialog(ServerPlayer player, HomeRecord home) {
		player.openDialog(Holder.direct(createDialog(renameDialogDefinition(home))));
	}

	static JsonObject renameDialogDefinition(HomeRecord home) {
		return inputDialogDefinition(
				"Rename " + home.getName(),
				"Enter a new name for this home.",
				"new_name",
				"New home name",
				32,
				"Rename",
				"renamehome \"" + home.getName() + "\" \"$(new_name)\"");
	}

	static void openRemoveDialog(ServerPlayer player, HomeRecord home) {
		player.openDialog(Holder.direct(createDialog(removeDialogDefinition(home))));
	}

	static JsonObject removeDialogDefinition(HomeRecord home) {
		JsonObject definition = new JsonObject();
		definition.addProperty("type", "minecraft:confirmation");
		definition.add("title", encodeComponent(Component.literal("Remove Home")));
		JsonArray body = new JsonArray();
		body.add(plainMessage(Component.literal(
				"Remove " + home.getName() + "? This also revokes all shares.")));
		definition.add("body", body);
		definition.add("yes", confirmationButton(
				"Remove",
				"Delete this home and revoke its shares.",
				runCommandAction(HomeCommands.removeCommand(home))));
		JsonObject cancel = new JsonObject();
		cancel.add("label", encodeComponent(Component.literal("Cancel")));
		definition.add("no", cancel);
		return definition;
	}

	static Dialog createDialog(JsonObject definition) {
		return Dialog.DIRECT_CODEC.parse(JsonOps.INSTANCE, definition)
				.getOrThrow(error -> new IllegalStateException("Could not build homes dialog: " + error));
	}

	static JsonObject homeListDefinition(
			List<HomeRecord> homes,
			UUID viewerId,
			String title,
			String emptyMessage
	) {
		JsonObject definition = new JsonObject();
		definition.addProperty("type", "minecraft:notice");
		definition.add("title", encodeComponent(Component.literal(title)));
		definition.add("external_title", encodeComponent(Component.literal(title)));

		JsonArray body = new JsonArray();
		if (homes.isEmpty()) {
			body.add(plainMessage(Component.literal(emptyMessage)));
		} else {
			for (HomeRecord home : homes) {
				body.add(plainMessage(homeRow(home, viewerId)));
			}
		}
		definition.add("body", body);

		JsonObject closeAction = new JsonObject();
		closeAction.add("label", encodeComponent(Component.literal("Close")));
		definition.add("action", closeAction);
		return definition;
	}

	private static JsonObject inputDialogDefinition(
			String title,
			String message,
			String inputKey,
			String inputLabel,
			int maxLength,
			String actionLabel,
			String commandTemplate
	) {
		JsonObject definition = new JsonObject();
		definition.addProperty("type", "minecraft:notice");
		definition.add("title", encodeComponent(Component.literal(title)));
		JsonArray body = new JsonArray();
		body.add(plainMessage(Component.literal(message)));
		definition.add("body", body);

		JsonObject input = new JsonObject();
		input.addProperty("key", inputKey);
		input.addProperty("type", "minecraft:text");
		input.add("label", encodeComponent(Component.literal(inputLabel)));
		input.addProperty("max_length", maxLength);
		JsonArray inputs = new JsonArray();
		inputs.add(input);
		definition.add("inputs", inputs);
		definition.add("action", confirmationButton(
				actionLabel,
				null,
				dynamicRunCommandAction(commandTemplate)));
		return definition;
	}

	private static JsonObject confirmationButton(String label, String tooltip, JsonObject action) {
		JsonObject button = new JsonObject();
		button.add("label", encodeComponent(Component.literal(label)));
		if (tooltip != null) {
			button.add("tooltip", encodeComponent(Component.literal(tooltip)));
		}
		if (action != null) {
			button.add("action", action);
		}
		return button;
	}

	private static JsonObject runCommandAction(String command) {
		JsonObject action = new JsonObject();
		action.addProperty("type", "run_command");
		action.addProperty("command", command);
		return action;
	}

	private static JsonObject dynamicRunCommandAction(String template) {
		JsonObject action = new JsonObject();
		action.addProperty("type", "dynamic/run_command");
		action.addProperty("template", template);
		return action;
	}

	private static JsonObject plainMessage(Component contents) {
		JsonObject body = new JsonObject();
		body.addProperty("type", "minecraft:plain_message");
		body.add("contents", encodeComponent(contents));
		body.addProperty("width", 500);
		return body;
	}

	static MutableComponent homeRow(HomeRecord home, UUID viewerId) {
		boolean owned = home.getOwnerId().equals(viewerId);
		String label = owned
				? home.getName()
				: home.getName() + " (shared by " + home.getOwnerName() + ")";
		MutableComponent row = Component.literal("- ")
				.append(Component.literal(label).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(" "))
				.append(HomeCommands.actionLink(
						"Teleport",
						HomeCommands.teleportCommand(viewerId, home),
						true,
						ChatFormatting.GREEN,
						"Teleport to " + home.getName()));
		if (owned) {
			row.append(Component.literal(" "))
					.append(HomeCommands.actionLink(
							"Share",
							HomeCommands.actionDialogCommand("share", home),
							true,
							ChatFormatting.AQUA,
							"Open the player-sharing form"));
			row.append(Component.literal(" "))
					.append(HomeCommands.actionLink(
							"Rename",
							HomeCommands.actionDialogCommand("rename", home),
							true,
							ChatFormatting.YELLOW,
							"Open the rename form"));
			row.append(Component.literal(" "))
					.append(HomeCommands.actionLink(
							"Remove",
							HomeCommands.actionDialogCommand("remove", home),
							true,
							ChatFormatting.RED,
							"Open the removal confirmation"));
		}
		return row;
	}

	private static JsonElement encodeComponent(Component component) {
		return ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, component)
				.getOrThrow(error -> new IllegalStateException("Could not encode homes dialog text: " + error));
	}
}
