package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a site within the simulation ledger. Derived from its owning region and a
 * region-local ordinal — see {@link SimIds}.
 */
public record SiteId(UUID uuid) implements SimId {
	public SiteId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code localOrdinal}-th site owned by {@code region}. */
	public static SiteId of(RegionId region, long localOrdinal) {
		return new SiteId(SimIds.derive(IdKind.SITE, region, localOrdinal));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static SiteId fromUuid(UUID uuid) {
		return new SiteId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.SITE;
	}

	@Override
	public String toString() {
		return display();
	}
}
