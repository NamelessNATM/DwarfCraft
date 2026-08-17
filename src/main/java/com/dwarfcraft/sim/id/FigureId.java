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

	/**
	 * The id of the {@code ordinal}-th figure the world itself minted, rather than a region (§A8).
	 *
	 * <p><b>One caller, and the reason it needs its own space is ordering.</b> A civilization's
	 * founding ruler exists in year 1, before any region has been generated, so there is no region
	 * whose ordinal counter could name them — and naming them out of a region's space anyway would
	 * hand out an id that region's own generation would later hand out again.
	 *
	 * <p>The preimage differs from {@link #of}'s in both length and content, so the two spaces do not
	 * meet; what makes an id unique inside <em>this</em> space is that the ordinal is the civilization
	 * ordinal, which {@link com.dwarfcraft.sim.history.CivPlacement} keeps dense and gap-free.
	 */
	public static FigureId ofWorld(long worldSeed, long ordinal) {
		return new FigureId(SimIds.deriveWorld(IdKind.FIGURE, worldSeed, ordinal));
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
