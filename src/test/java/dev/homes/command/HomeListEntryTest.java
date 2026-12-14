package dev.homes.command;

import dev.homes.data.HomeRecord;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HomeListEntryTest {
	@Test
	void ownedHomeTeleportCommandQuotesNamesWithSpaces() {
		UUID ownerId = UUID.randomUUID();
		HomeRecord home = new HomeRecord(
				ownerId, "Owner", "Base Camp", "minecraft:overworld", 1, 2, 3, 0, 0);

		assertEquals("/home \"Base Camp\"", HomeCommands.teleportCommand(ownerId, home));
	}

	@Test
	void sharedHomeTeleportCommandIncludesOwnerAndQuotedName() {
		UUID ownerId = UUID.randomUUID();
		UUID viewerId = UUID.randomUUID();
		HomeRecord home = new HomeRecord(
				ownerId, "Owner", "Base Camp", "minecraft:overworld", 1, 2, 3, 0, 0);

		assertEquals("/home shared Owner \"Base Camp\"", HomeCommands.teleportCommand(viewerId, home));
	}

	@Test
	void homeActionsPrepareCommandsWithTheSelectedHomeName() {
		HomeRecord home = new HomeRecord(
				UUID.randomUUID(), "Owner", "Base Camp", "minecraft:overworld", 1, 2, 3, 0, 0);

		assertEquals("/sharehome \"Base Camp\" ", HomeCommands.shareCommand(home));
		assertEquals("/renamehome \"Base Camp\" ", HomeCommands.renameCommand(home));
		assertEquals("/delhome \"Base Camp\"", HomeCommands.removeCommand(home));
	}

	@Test
	void actionLinkUsesRunCommandOnlyWhenRequested() {
		var teleport = HomeCommands.actionLink(
				"Teleport", "/home \"Base Camp\"", true, ChatFormatting.GREEN, "Teleport to home");
		var remove = HomeCommands.actionLink(
				"Remove", "/delhome \"Base Camp\"", false, ChatFormatting.RED, "Confirm in chat");

		assertEquals(
				new ClickEvent.RunCommand("/home \"Base Camp\""),
				teleport.getStyle().getClickEvent());
		assertEquals(
				new ClickEvent.SuggestCommand("/delhome \"Base Camp\""),
				remove.getStyle().getClickEvent());
	}
}
