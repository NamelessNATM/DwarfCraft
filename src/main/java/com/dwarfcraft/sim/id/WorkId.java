package com.dwarfcraft.sim.id;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a work within the simulation ledger — see {@link SimIds}.
 *
 * <p><b>Two derivations, one per clock, and nothing downstream can tell them apart.</b> A work
 * composed during generation is named by the region that wrote it and a region-local ordinal, which
 * is what lets separate workers name their literature with no shared counter (§S4.5). A work
 * composed during play belongs to no region — the player writing it may be standing anywhere, and
 * the region they are standing in is dropped and re-derived without their book changing (§2.1) — so
 * it is named by the world and an ordinal, the same way a civilization is.
 *
 * <p>Both produce a plain {@link WorkId}. A ledger, a carrier and a byline see one kind of id, which
 * is what §2.7 means by one data path: an id that said which clock composed it would be a mark on
 * every physical copy of a player's book.
 */
public record WorkId(UUID uuid) implements SimId {
	public WorkId {
		Objects.requireNonNull(uuid, "uuid");
	}

	/** The id of the {@code localOrdinal}-th work owned by {@code region}. */
	public static WorkId of(RegionId region, long localOrdinal) {
		return new WorkId(SimIds.derive(IdKind.WORK, region, localOrdinal));
	}

	/**
	 * The id of the {@code ordinal}-th work composed during play in the world with {@code worldSeed}
	 * (§2.7).
	 *
	 * <p>World-scale rather than region-scale because live composition has no region to hang off. The
	 * ordinal is allocated by the content ledger, which is the only thing in the world that knows how
	 * many works have been composed on this clock — unlike a region's space, which is derived and
	 * needs no counter because a re-run of the same pass allocates the same ordinals in the same
	 * order. A live act happens once and is never re-derived, so the count has to be written down.
	 */
	public static WorkId ofWorld(long worldSeed, long ordinal) {
		return new WorkId(SimIds.deriveWorld(IdKind.WORK, worldSeed, ordinal));
	}

	/** Reconstructs an id from persisted or transmitted bytes. Does not verify derivation. */
	public static WorkId fromUuid(UUID uuid) {
		return new WorkId(uuid);
	}

	@Override
	public IdKind kind() {
		return IdKind.WORK;
	}

	@Override
	public String toString() {
		return display();
	}
}
