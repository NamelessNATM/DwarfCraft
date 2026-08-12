package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a war between civilizations. World-scale, like the civilizations it names.
 */
public record WarId(UUID uuid) implements SimId {
	public WarId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code ordinal}-th war of the world with {@code worldSeed}. */
	public static WarId of(long worldSeed, long ordinal) {
		return new WarId(SimIds.deriveWorld(IdKind.WAR, worldSeed, ordinal));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static WarId fromUuid(UUID uuid) {
		return new WarId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.WAR;
	}

	@Override
	public String toString() {
		return display();
	}
}
