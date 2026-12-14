package dev.homes.data;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomeRecordTest {
	@Test
	void normalizesNamesCaseInsensitivelyAndTrimsWhitespace() {
		assertEquals("base camp", HomeRecord.normalizeName("  Base Camp  "));
	}

	@Test
	void acceptsThirtyTwoUnicodeCharacters() {
		assertEquals("家".repeat(32), HomeRecord.normalizeName("家".repeat(32)));
	}

	@Test
	void rejectsBlankLongAndUnsupportedNames() {
		assertThrows(IllegalArgumentException.class, () -> HomeRecord.normalizeName("   "));
		assertThrows(IllegalArgumentException.class, () -> HomeRecord.normalizeName("a".repeat(33)));
		assertThrows(IllegalArgumentException.class, () -> HomeRecord.normalizeName("home/secret"));
	}

	@Test
	void copiesShareGrantsWithoutSharingMutableState() {
		HomeRecord original = new HomeRecord(
				UUID.randomUUID(), "Owner", "Home", "minecraft:overworld", 1, 2, 3, 0, 0);
		UUID guest = UUID.randomUUID();
		original.grantAccess(guest, "Guest");

		HomeRecord copy = original.copy();
		copy.revokeAccess(guest);

		assertTrue(original.isSharedWith(guest));
	}

	@Test
	void renamingPreservesDestinationAndShareGrants() {
		HomeRecord original = new HomeRecord(
				UUID.randomUUID(), "Owner", "Old Name", "minecraft:the_nether", 12, 34, 56, 90, 10);
		UUID guest = UUID.randomUUID();
		original.grantAccess(guest, "Guest");

		HomeRecord renamed = original.renamed("New Name");

		assertEquals("New Name", renamed.getName());
		assertEquals(original.getDimensionId(), renamed.getDimensionId());
		assertEquals(original.getSharedPlayers(), renamed.getSharedPlayers());
		assertEquals(original.getX(), renamed.getX(), 0.0);
		assertEquals(original.getY(), renamed.getY(), 0.0);
		assertEquals(original.getZ(), renamed.getZ(), 0.0);
		assertEquals(original.getYaw(), renamed.getYaw(), 0.0);
		assertEquals(original.getPitch(), renamed.getPitch(), 0.0);
	}
}
