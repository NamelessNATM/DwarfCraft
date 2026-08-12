package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a event within the simulation ledger. Derived from its owning region and a
 * region-local ordinal — see {@link SimIds}.
 */
public record EventId(UUID uuid) implements SimId {
	public EventId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code localOrdinal}-th event owned by {@code region}. */
	public static EventId of(RegionId region, long localOrdinal) {
		return new EventId(SimIds.derive(IdKind.EVENT, region, localOrdinal));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static EventId fromUuid(UUID uuid) {
		return new EventId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.EVENT;
	}

	@Override
	public String toString() {
		return display();
	}
}
