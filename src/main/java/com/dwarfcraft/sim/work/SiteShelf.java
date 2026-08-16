package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.SiteId;

/**
 * How many books a place held in a given year, asked of whoever is holding the records (§2.4).
 *
 * <p>One question, because it is the only one anything outside this package needs to ask a shelf:
 * whether a site kept books at all when something happened there. {@link Library#volumes(SiteId,
 * int)} answers it for a region mid-pass, as a fold over the same two logs a flat count folds over
 * — what was composed here and what was copied here — stopped at a year rather than run to the end.
 *
 * <p><b>The year is not a refinement, it is the question.</b> A proxy is minted when a buffer
 * freezes but stamps a fact about the year a work was written, and by the freeze every place that
 * ever wrote anything holds a literature. Asked flat, the "this place has nowhere to keep it" branch
 * is unreachable and no author ever walks away with his own manuscript (§2.4). A shelf with no clock
 * can only answer about the present, and the present is not when the book was finished.
 *
 * <p><b>A count rather than a building.</b> Which structure in a place would shelve a thing is
 * region state settled at realisation (§S6.2), so nothing global may name one; what a global record
 * can ask is whether this place keeps a library at all, and a place that keeps books is a place that
 * has somewhere to put them.
 */
@FunctionalInterface
public interface SiteShelf {
	/**
	 * Every copy of every work that was at {@code site} by the end of {@code asOfYear}. Zero for a
	 * place that had never held a book by then.
	 */
	int volumes(SiteId site, int asOfYear);
}
