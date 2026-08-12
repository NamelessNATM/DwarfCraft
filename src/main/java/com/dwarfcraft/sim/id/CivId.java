package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a civilization. World-scale (§A8): derived from the world seed and an
 * ordinal, because a civilization outlives and outgrows any region it started in.
 */
public record CivId(UUID uuid) implements SimId {
	public CivId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code ordinal}-th civ of the world with {@code worldSeed}. */
	public static CivId of(long worldSeed, long ordinal) {
		return new CivId(SimIds.deriveWorld(IdKind.CIV, worldSeed, ordinal));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static CivId fromUuid(UUID uuid) {
		return new CivId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.CIV;
	}

	@Override
	public String toString() {
		return display();
	}
}
