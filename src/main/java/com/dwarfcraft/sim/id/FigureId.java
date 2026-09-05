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

	/**
	 * The id of the {@code ordinal}-th person {@code entity} has named (§59.7, §59.6, §7.3).
	 *
	 * <p><b>A third space, and it needs one for {@link #ofWorld}'s reason turned around.</b> The
	 * founding ruler is the world's n-th world-scale figure and is numbered by the world; the nine
	 * people minted beside him are not the world's n-th anything, and numbering them out of the
	 * world's space would mean interleaving two counters that both start at the civilization ordinal
	 * and handing the same id out twice. The tuple that names a founder is the civilization plus
	 * their place in its founding cohort, which is the shape {@link GovernmentId} takes over a site.
	 *
	 * <p>The preimage is an {@link EntityId} rather than a {@link RegionId}, and the kind tag is the
	 * same, so this cannot collide with a region's figures either: two different parents hash to two
	 * different spaces.
	 *
	 * <p><b>The preimage is the entity and not the civilization, settled by V7.3.</b> The residue
	 * cascade is typed on {@link EntityId} because a site government is the same kind of thing to a
	 * seat as a civilization is, so tier 3 mints into whichever of them the empty seat belongs to, and
	 * a civ-typed preimage would have been right until the second caller. Nothing derived before this
	 * moved: a {@link CivId} hashes here exactly as it did through the door this widened, so every id
	 * in every save written before it is byte-identical.
	 *
	 * <p><b>The sequence continues past the founding, and the ordinal is the roster's size</b>
	 * (§59.6): a stranger promoted out of the settlement's anonymous population is named by the
	 * civilization and their place in its named population, which is the same tuple a founder has.
	 * That cannot hand an ordinal out twice, because a roster is cumulative and keeps its dead
	 * ({@link com.dwarfcraft.sim.history.WorldHistory#rosterOf}) — and it needs no counter stored
	 * anywhere, which is what lets a promotion in year 200 be derived from the committed record
	 * alone.
	 */
	public static FigureId ofEntity(EntityId entity, long ordinal) {
		return new FigureId(SimIds.derive(IdKind.FIGURE, entity, ordinal));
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
