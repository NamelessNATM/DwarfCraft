package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a figure within the simulation ledger. Derived from its owning region and a
 * region-local ordinal — see {@link SimIds}.
 */
public record FigureId(UUID uuid) implements SimId {
	public FigureId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code localOrdinal}-th figure owned by {@code region}. */
	public static FigureId of(RegionId region, long localOrdinal) {
		return new FigureId(SimIds.derive(IdKind.FIGURE, region, localOrdinal));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static FigureId fromUuid(UUID uuid) {
		return new FigureId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.FIGURE;
	}

	@Override
	public String toString() {
		return display();
	}
}
