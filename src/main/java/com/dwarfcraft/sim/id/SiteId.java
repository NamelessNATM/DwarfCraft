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

	/**
	 * The id of the {@code ordinal}-th site the world itself founded, rather than a region (§S3.3).
	 *
	 * <p><b>One caller, and it needs its own space for the reason {@link FigureId#ofWorld} does.</b>
	 * A civilization's founding site is secured in year 1, before any region has been generated, so
	 * there is no region whose ordinal counter could name it — and naming it out of a region's space
	 * anyway would hand out an id that region's own generation would later hand out again, which is
	 * the collision {@code RegionScratch.nextSiteId} cannot see coming.
	 *
	 * <p>The preimage differs from {@link #of}'s in both length and content, so the two spaces do not
	 * meet. What makes an id unique inside <em>this</em> space is that the ordinal is the civilization
	 * ordinal and a year-1 founding secures one site per civilization, which
	 * {@link com.dwarfcraft.sim.history.CivPlacement} keeps dense and gap-free.
	 */
	public static SiteId ofWorld(long worldSeed, long ordinal) {
		return new SiteId(SimIds.deriveWorld(IdKind.SITE, worldSeed, ordinal));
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
