package dev.homes.command;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.homes.data.HomeRecord;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.ComponentSerialization;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class HomeDialogsTest {
	@BeforeAll
	static void bootstrapMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void ownedHomesDialogHasOrderedClickableActionsOnEachRow() {
		UUID viewerId = UUID.randomUUID();
		HomeRecord home = new HomeRecord(
				viewerId, "Owner", "Base Camp", "minecraft:overworld", 1, 2, 3, 0, 0);

		JsonObject definition = HomeDialogs.homeListDefinition(
				List.of(home), viewerId, "My Homes", "You have no saved homes.");
		JsonArray body = definition.getAsJsonArray("body");
		JsonElement contents = body.get(0).getAsJsonObject().get("contents");

		assertEquals("minecraft:notice", definition.get("type").getAsString());
		assertEquals(1, body.size());
		assertEquals(List.of("[Teleport]", "[Share]", "[Rename]", "[Remove]"),
				clickableLabels(contents));
		assertEquals("/home \"Base Camp\"", clickCommand(contents, "[Teleport]"));
		assertEquals("run_command", clickAction(contents, "[Share]").get("action").getAsString());
		assertEquals("run_command", clickAction(contents, "[Rename]").get("action").getAsString());
		assertEquals("run_command", clickAction(contents, "[Remove]").get("action").getAsString());
		assertEquals("/homes share \"Base Camp\"", clickCommand(contents, "[Share]"));
		assertEquals("/homes rename \"Base Camp\"", clickCommand(contents, "[Rename]"));
		assertEquals("/homes remove \"Base Camp\"", clickCommand(contents, "[Remove]"));
		assertNotNull(HomeDialogs.createDialog(definition));
	}

	@Test
	void shareAndRenameDialogsSubmitTheirTextInputsToServerCommands() {
		HomeRecord home = new HomeRecord(
				UUID.randomUUID(), "Owner", "Base Camp", "minecraft:overworld", 1, 2, 3, 0, 0);

		JsonObject share = HomeDialogs.shareDialogDefinition(home);
		JsonObject rename = HomeDialogs.renameDialogDefinition(home);

		assertEquals("player", share.getAsJsonArray("inputs").get(0)
				.getAsJsonObject().get("key").getAsString());
		assertEquals("dynamic/run_command", actionType(share));
		assertEquals("sharehome \"Base Camp\" $(player)", actionTemplate(share));
		assertEquals("new_name", rename.getAsJsonArray("inputs").get(0)
				.getAsJsonObject().get("key").getAsString());
		assertEquals("dynamic/run_command", actionType(rename));
		assertEquals("renamehome \"Base Camp\" \"$(new_name)\"", actionTemplate(rename));
		assertNotNull(HomeDialogs.createDialog(share));
		assertNotNull(HomeDialogs.createDialog(rename));
	}

	@Test
	void removeDialogRequiresConfirmationBeforeDeleting() {
		HomeRecord home = new HomeRecord(
				UUID.randomUUID(), "Owner", "Base Camp", "minecraft:overworld", 1, 2, 3, 0, 0);
		JsonObject definition = HomeDialogs.removeDialogDefinition(home);
		JsonObject yesAction = definition.getAsJsonObject("yes").getAsJsonObject("action");

		assertEquals("minecraft:confirmation", definition.get("type").getAsString());
		assertEquals("/delhome \"Base Camp\"", yesAction.get("command").getAsString());
		assertNotNull(definition.getAsJsonObject("no"));
		assertNotNull(HomeDialogs.createDialog(definition));
	}

	@Test
	void emptyHomeListShowsAnEmptyStateInsteadOfAnEmptyDialog() {
		JsonObject definition = HomeDialogs.homeListDefinition(
				List.of(), UUID.randomUUID(), "My Homes", "You have no saved homes.");
		JsonElement contents = definition.getAsJsonArray("body").get(0)
				.getAsJsonObject().get("contents");

		assertEquals("You have no saved homes.", contents.getAsString());
		assertNotNull(HomeDialogs.createDialog(definition));
	}

	@Test
	void dialogIncludesEveryHomeBeyondTheOldChatPageLimit() {
		UUID viewerId = UUID.randomUUID();
		List<HomeRecord> homes = java.util.stream.IntStream.rangeClosed(1, 25)
				.mapToObj(index -> new HomeRecord(
						viewerId,
						"Owner",
						"Home " + index,
						"minecraft:overworld",
						index,
						64,
						index,
						0,
						0))
				.toList();

		JsonObject definition = HomeDialogs.homeListDefinition(
				homes, viewerId, "My Homes", "You have no saved homes.");

		assertEquals(25, definition.getAsJsonArray("body").size());
		assertNotNull(HomeDialogs.createDialog(definition));
	}

	@Test
	void sharedHomeRowOnlyOffersTeleport() {
		UUID ownerId = UUID.randomUUID();
		UUID viewerId = UUID.randomUUID();
		HomeRecord home = new HomeRecord(
				ownerId, "Owner", "Base Camp", "minecraft:overworld", 1, 2, 3, 0, 0);

		JsonElement contents = ComponentSerialization.CODEC
				.encodeStart(JsonOps.INSTANCE, HomeDialogs.homeRow(home, viewerId))
				.getOrThrow(error -> new AssertionError(error));

		assertEquals("/home shared Owner \"Base Camp\"", clickCommand(contents, "[Teleport]"));
		assertNull(findComponent(contents, "[Share]"));
		assertNull(findComponent(contents, "[Rename]"));
		assertNull(findComponent(contents, "[Remove]"));
	}

	private static String clickCommand(JsonElement contents, String label) {
		return clickAction(contents, label).get("command").getAsString();
	}

	private static JsonObject clickAction(JsonElement contents, String label) {
		JsonObject component = findComponent(contents, label);
		assertNotNull(component, "Missing component " + label);
		return component.getAsJsonObject("click_event");
	}

	private static String actionType(JsonObject definition) {
		return definition.getAsJsonObject("action").getAsJsonObject("action")
				.get("type").getAsString();
	}

	private static String actionTemplate(JsonObject definition) {
		return definition.getAsJsonObject("action").getAsJsonObject("action")
				.get("template").getAsString();
	}

	private static JsonObject findComponent(JsonElement element, String label) {
		if (!element.isJsonObject()) {
			return null;
		}
		JsonObject object = element.getAsJsonObject();
		if (object.has("text") && label.equals(object.get("text").getAsString())) {
			return object;
		}
		JsonArray extra = object.getAsJsonArray("extra");
		if (extra != null) {
			for (JsonElement child : extra) {
				JsonObject match = findComponent(child, label);
				if (match != null) {
					return match;
				}
			}
		}
		return null;
	}

	private static List<String> clickableLabels(JsonElement element) {
		List<String> labels = new ArrayList<>();
		collectClickableLabels(element, labels);
		return labels;
	}

	private static void collectClickableLabels(JsonElement element, List<String> labels) {
		if (!element.isJsonObject()) {
			return;
		}
		JsonObject object = element.getAsJsonObject();
		if (object.has("click_event") && object.has("text")) {
			labels.add(object.get("text").getAsString());
		}
		JsonArray extra = object.getAsJsonArray("extra");
		if (extra != null) {
			for (JsonElement child : extra) {
				collectClickableLabels(child, labels);
			}
		}
	}
}
