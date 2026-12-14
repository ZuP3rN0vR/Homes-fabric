package dev.homes.data;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class HomeRecord {
	private String ownerId;
	private String ownerName;
	private String name;
	private String normalizedName;
	private String dimensionId;
	private double x;
	private double y;
	private double z;
	private float yaw;
	private float pitch;
	private Map<String, String> sharedPlayers = new LinkedHashMap<>();

	private HomeRecord() {
	}

	public HomeRecord(
			UUID ownerId,
			String ownerName,
			String name,
			String dimensionId,
			double x,
			double y,
			double z,
			float yaw,
			float pitch
	) {
		if (ownerId == null) {
			throw new IllegalArgumentException("Owner UUID cannot be null");
		}
		this.ownerId = ownerId.toString();
		if (ownerName == null || ownerName.isBlank()) {
			throw new IllegalArgumentException("Owner name cannot be blank");
		}
		this.ownerName = ownerName;
		setName(name);
		if (dimensionId == null || dimensionId.isBlank()) {
			throw new IllegalArgumentException("Dimension ID cannot be blank");
		}
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
				|| !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
			throw new IllegalArgumentException("Home coordinates and rotation must be finite");
		}
		this.dimensionId = dimensionId;
		this.x = x;
		this.y = y;
		this.z = z;
		this.yaw = yaw;
		this.pitch = pitch;
	}

	public HomeRecord copy() {
		HomeRecord copy = new HomeRecord(
				getOwnerId(), ownerName, name, dimensionId, x, y, z, yaw, pitch
		);
		if (sharedPlayers == null) {
			throw new IllegalStateException("Home has invalid share data");
		}
		copy.sharedPlayers.putAll(sharedPlayers);
		return copy;
	}

	public HomeRecord renamed(String newName) {
		return new HomeRecord(
				getOwnerId(), ownerName, newName, dimensionId, x, y, z, yaw, pitch
		).copySharesFrom(this);
	}

	HomeRecord copySharesFrom(HomeRecord other) {
		if (sharedPlayers == null || other.sharedPlayers == null) {
			throw new IllegalStateException("Home has invalid share data");
		}
		sharedPlayers.putAll(other.sharedPlayers);
		return this;
	}

	public static String normalizeName(String input) {
		if (input == null) {
			throw new IllegalArgumentException("Home name cannot be null");
		}

		String trimmed = input.strip();
		int length = trimmed.codePointCount(0, trimmed.length());
		if (length < 1 || length > 32) {
			throw new IllegalArgumentException("Home name must contain 1 to 32 characters");
		}

		for (int offset = 0; offset < trimmed.length();) {
			int codePoint = trimmed.codePointAt(offset);
			if (!Character.isLetterOrDigit(codePoint)
					&& codePoint != ' '
					&& codePoint != '_'
					&& codePoint != '-') {
				throw new IllegalArgumentException("Home name contains an unsupported character");
			}
			offset += Character.charCount(codePoint);
		}

		return trimmed.toLowerCase(Locale.ROOT);
	}

	private void setName(String name) {
		String normalized = normalizeName(name);
		this.name = name.strip();
		this.normalizedName = normalized;
	}

	public UUID getOwnerId() {
		return UUID.fromString(ownerId);
	}

	public String getOwnerName() {
		return ownerName;
	}

	public String getName() {
		return name;
	}

	public String getNormalizedName() {
		return normalizedName;
	}

	public String getDimensionId() {
		return dimensionId;
	}

	public double getX() {
		return x;
	}

	public double getY() {
		return y;
	}

	public double getZ() {
		return z;
	}

	public float getYaw() {
		return yaw;
	}

	public float getPitch() {
		return pitch;
	}

	public boolean isSharedWith(UUID playerId) {
		return sharedPlayers.containsKey(playerId.toString());
	}

	public Map<String, String> getSharedPlayers() {
		if (sharedPlayers == null) {
			throw new IllegalStateException("Home has invalid share data");
		}
		return Map.copyOf(sharedPlayers);
	}

	boolean grantAccess(UUID playerId, String playerName) {
		if (sharedPlayers == null) {
			throw new IllegalStateException("Home has invalid share data");
		}
		return sharedPlayers.putIfAbsent(playerId.toString(), playerName) == null;
	}

	boolean revokeAccess(UUID playerId) {
		if (sharedPlayers == null) {
			throw new IllegalStateException("Home has invalid share data");
		}
		return sharedPlayers.remove(playerId.toString()) != null;
	}
}
