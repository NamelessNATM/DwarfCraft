package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;

import java.util.Objects;

/**
 * Whether one named person is known to have died — the probe §S3.6.1's first conjunct is asked
 * through.
 *
 * <p><b>It exists because the two tiers hold their dead in different places.</b> A pass over a region
 * holds people, as drafts, and {@link FigureBook#isDead} is the question asked of them. The world
 * tier holds none: it steps no figures, has no {@code living()} and records no death — what it has is
 * the always-resident ledger, where a death is a year on a record and a stripped record is a
 * tombstone (§S6.2, §S8.3). Both can answer this question by id; neither can answer the other's.
 *
 * <p><b>One fact, two views, and not a second record of it.</b> Nothing here stores anything. A
 * scope's default answer is its own book's, so a tier with people needs no wiring at all, and the
 * world tier declares the ledger it already has.
 *
 * <h2>Unknown is alive, and that polarity is load-bearing</h2>
 *
 * <p>Somebody this scope cannot resolve answers false, exactly as {@link FigureBook#isDead} does. A
 * dissolution therefore needs positive evidence of death for every roster figure, so no partial view
 * of a world can bury a civilization on the strength of not having heard of its people (§S3.6.1).
 * The error is towards a civilization standing, which is the only direction a one-way latch may err
 * in (§S3.6.2).
 */
public interface Liveness {
	/** Whether {@code figure} is known to have died. False for anybody this scope cannot resolve. */
	boolean isDead(FigureId figure);

	/** A view that knows of no deaths. What a scope holding neither people nor a ledger answers. */
	static Liveness unknown() {
		return figure -> false;
	}

	/** The people a pass is stepping: a region's own drafts, and their deaths as it records them. */
	static Liveness of(FigureBook book) {
		Objects.requireNonNull(book, "book");
		return book::isDead;
	}

	/**
	 * The world's records. Resolution never fails and never loads a region (§S2.3), so this is a map
	 * probe against always-resident state — which is what lets the world tier answer about a king it
	 * does not step and cannot see.
	 *
	 * <p>Read through {@link FigureView} rather than {@link Figure}: a stripped record is a tombstone
	 * carrying the death year and nothing else, and a caller that downcast to reach the full record
	 * would report the world's oldest dead as alive.
	 */
	static Liveness of(FigureLedger ledger) {
		Objects.requireNonNull(ledger, "ledger");
		return figure -> ledger.resolve(figure).map(FigureView::isDead).orElse(false);
	}
}
