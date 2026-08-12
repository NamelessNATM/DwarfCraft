package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a region: the root of the id namespace and the unit of ownership for ordinal
 * allocation. Every other id is derived beneath exactly one region, which is what lets separate
 * workers mint ids without a shared counter.
 */
public record RegionId(UUID uuid) implements SimId {
	public RegionId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the region at {@code (regionX, regionZ)} in the world with {@code worldSeed}. */
	public static RegionId of(long worldSeed, int regionX, int regionZ) {
		return new RegionId(SimIds.deriveRegion(worldSeed, regionX, regionZ));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static RegionId fromUuid(UUID uuid) {
		return new RegionId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.REGION;
	}

	@Override
	public String toString() {
		return display();
	}
}
