package dev.homes.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

public final class HomeStore {
	public enum RenameResult {
		RENAMED,
		HOME_NOT_FOUND,
		NAME_IN_USE
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("homes");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<MinecraftServer, HomeStore> STORES = new WeakHashMap<>();

	private final Path file;
	private Map<String, LinkedHashMap<String, HomeRecord>> homes;

	private HomeStore(Path file, Map<String, LinkedHashMap<String, HomeRecord>> homes) {
		this.file = file;
		this.homes = homes;
	}

	public static void registerLifecycleEvents() {
		ServerLifecycleEvents.SERVER_STARTING.register(HomeStore::load);
		ServerLifecycleEvents.SERVER_STOPPING.register(HomeStore::unload);
	}

	private static void load(MinecraftServer server) {
		Path file = server.getWorldPath(LevelResource.ROOT).resolve("homes.json");
		StoreDocument document;
		try {
			document = GSON.fromJson(Files.readString(file), StoreDocument.class);
		} catch (NoSuchFileException exception) {
			document = new StoreDocument();
		} catch (IOException | JsonParseException exception) {
			throw new IllegalStateException("Unable to load homes data from " + file, exception);
		}

		if (document == null || document.schemaVersion != 1 || document.homes == null) {
			throw new IllegalStateException("Homes data has an unsupported or invalid format: " + file);
		}

		validate(document.homes, file);
		synchronized (STORES) {
			STORES.put(server, new HomeStore(file, document.homes));
		}
		LOGGER.info("Loaded homes data for world from {}", file);
	}

	private static void unload(MinecraftServer server) {
		synchronized (STORES) {
			STORES.remove(server);
		}
	}

	public static HomeStore forServer(MinecraftServer server) {
		synchronized (STORES) {
			HomeStore store = STORES.get(server);
			if (store == null) {
				throw new IllegalStateException("Homes data was not initialized for this server");
			}
			return store;
		}
	}

	public static HomeStore forPlayer(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			throw new IllegalStateException("Player is not attached to a server level");
		}
		return forServer(server);
	}

	public void saveHome(ServerPlayer player, String name) throws IOException {
		String key = HomeRecord.normalizeName(name);
		Map<String, LinkedHashMap<String, HomeRecord>> updated = copyHomes();
		String ownerId = player.getUUID().toString();
		LinkedHashMap<String, HomeRecord> owned = updated.computeIfAbsent(ownerId, ignored -> new LinkedHashMap<>());

		HomeRecord replacement = new HomeRecord(
				player.getUUID(),
				player.getGameProfile().name(),
				name,
				player.level().dimension().identifier().toString(),
				player.getX(),
				player.getY(),
				player.getZ(),
				player.getYRot(),
				player.getXRot()
		);
		HomeRecord previous = owned.get(key);
		if (previous != null) {
			replacement = replacement.copySharesFrom(previous);
		}
		owned.put(key, replacement);
		commit(updated);
	}

	public Optional<HomeRecord> findOwned(UUID ownerId, String name) {
		String key = HomeRecord.normalizeName(name);
		Map<String, HomeRecord> owned = homes.get(ownerId.toString());
		return Optional.ofNullable(owned == null ? null : owned.get(key));
	}

	public Optional<HomeRecord> findVisible(UUID viewerId, UUID ownerId, String name) {
		Optional<HomeRecord> home = findOwned(ownerId, name);
		return home.filter(record -> record.getOwnerId().equals(viewerId) || record.isSharedWith(viewerId));
	}

	public List<HomeRecord> visibleTo(UUID viewerId) {
		List<HomeRecord> visible = new ArrayList<>();
		for (Map<String, HomeRecord> owned : homes.values()) {
			for (HomeRecord home : owned.values()) {
				if (home.getOwnerId().equals(viewerId) || home.isSharedWith(viewerId)) {
					visible.add(home);
				}
			}
		}
		visible.sort(Comparator.comparing(HomeRecord::getName, String.CASE_INSENSITIVE_ORDER)
				.thenComparing(home -> home.getOwnerId().toString()));
		return List.copyOf(visible);
	}

	public boolean deleteHome(UUID ownerId, String name) throws IOException {
		String key = HomeRecord.normalizeName(name);
		Map<String, LinkedHashMap<String, HomeRecord>> updated = copyHomes();
		LinkedHashMap<String, HomeRecord> owned = updated.get(ownerId.toString());
		if (owned == null || owned.remove(key) == null) {
			return false;
		}
		if (owned.isEmpty()) {
			updated.remove(ownerId.toString());
		}
		commit(updated);
		return true;
	}

	public RenameResult renameHome(UUID ownerId, String oldName, String newName) throws IOException {
		String oldKey = HomeRecord.normalizeName(oldName);
		String newKey = HomeRecord.normalizeName(newName);
		Map<String, LinkedHashMap<String, HomeRecord>> updated = copyHomes();
		LinkedHashMap<String, HomeRecord> owned = updated.get(ownerId.toString());
		HomeRecord existing = owned == null ? null : owned.get(oldKey);
		if (existing == null) {
			return RenameResult.HOME_NOT_FOUND;
		}
		if (!oldKey.equals(newKey) && owned.containsKey(newKey)) {
			return RenameResult.NAME_IN_USE;
		}

		HomeRecord renamed = existing.renamed(newName);
		owned.remove(oldKey);
		owned.put(newKey, renamed);
		commit(updated);
		return RenameResult.RENAMED;
	}

	public boolean shareHome(UUID ownerId, String name, UUID targetId, String targetName) throws IOException {
		String key = HomeRecord.normalizeName(name);
		Map<String, LinkedHashMap<String, HomeRecord>> updated = copyHomes();
		Map<String, HomeRecord> owned = updated.get(ownerId.toString());
		HomeRecord home = owned == null ? null : owned.get(key);
		if (home == null || !home.grantAccess(targetId, targetName)) {
			return false;
		}
		commit(updated);
		return true;
	}

	public boolean revokeShare(UUID ownerId, String name, UUID targetId) throws IOException {
		String key = HomeRecord.normalizeName(name);
		Map<String, LinkedHashMap<String, HomeRecord>> updated = copyHomes();
		Map<String, HomeRecord> owned = updated.get(ownerId.toString());
		HomeRecord home = owned == null ? null : owned.get(key);
		if (home == null || !home.revokeAccess(targetId)) {
			return false;
		}
		commit(updated);
		return true;
	}

	public boolean revokeShare(UUID ownerId, String name, String targetName) throws IOException {
		HomeRecord home = findOwned(ownerId, name).orElse(null);
		if (home == null || targetName == null || targetName.isBlank()) {
			return false;
		}
		for (Map.Entry<String, String> sharedPlayer : home.getSharedPlayers().entrySet()) {
			if (sharedPlayer.getValue().equalsIgnoreCase(targetName)) {
				return revokeShare(ownerId, name, UUID.fromString(sharedPlayer.getKey()));
			}
		}
		return false;
	}

	private Map<String, LinkedHashMap<String, HomeRecord>> copyHomes() {
		Map<String, LinkedHashMap<String, HomeRecord>> copy = new LinkedHashMap<>();
		for (Map.Entry<String, LinkedHashMap<String, HomeRecord>> owner : homes.entrySet()) {
			LinkedHashMap<String, HomeRecord> owned = new LinkedHashMap<>();
			for (Map.Entry<String, HomeRecord> home : owner.getValue().entrySet()) {
				owned.put(home.getKey(), home.getValue().copy());
			}
			copy.put(owner.getKey(), owned);
		}
		return copy;
	}

	private void commit(Map<String, LinkedHashMap<String, HomeRecord>> updated) throws IOException {
		StoreDocument document = new StoreDocument();
		document.homes = updated;
		write(document);
		homes = updated;
	}

	private void write(StoreDocument document) throws IOException {
		Files.createDirectories(file.getParent());
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temporary, GSON.toJson(document));
		try {
			Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException exception) {
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static void validate(Map<String, LinkedHashMap<String, HomeRecord>> homes, Path file) {
		try {
			for (Map.Entry<String, LinkedHashMap<String, HomeRecord>> owner : homes.entrySet()) {
				UUID ownerId = UUID.fromString(owner.getKey());
				if (owner.getValue() == null) {
					throw new IllegalStateException("Owner home list cannot be null");
				}
				for (Map.Entry<String, HomeRecord> home : owner.getValue().entrySet()) {
					HomeRecord record = home.getValue();
					if (record == null
							|| !record.getOwnerId().equals(ownerId)
							|| !record.getNormalizedName().equals(home.getKey())
							|| !HomeRecord.normalizeName(record.getName()).equals(home.getKey())) {
						throw new IllegalStateException("Home record is inconsistent");
					}
					record.copy();
					Identifier.parse(record.getDimensionId());
					for (Map.Entry<String, String> share : record.getSharedPlayers().entrySet()) {
						UUID.fromString(share.getKey());
						if (share.getValue() == null || share.getValue().isBlank()) {
							throw new IllegalStateException("Shared player name cannot be blank");
						}
					}
				}
			}
		} catch (RuntimeException exception) {
			throw new IllegalStateException("Invalid homes data in " + file, exception);
		}
	}

	private static final class StoreDocument {
		private int schemaVersion = 1;
		private Map<String, LinkedHashMap<String, HomeRecord>> homes = new LinkedHashMap<>();
	}
}
