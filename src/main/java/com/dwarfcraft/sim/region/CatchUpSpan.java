package com.dwarfcraft.sim.region;

/**
 * The years a region owes: from the last year it was simulated to the year the world is in now
 * (§S7.3).
 *
 * <p>This exists as a type rather than as two loose ints because the baseline is the thing that
 * goes wrong. A region re-entered after eviction owes the years since it was last simulated, not
 * its whole history — and a pass handed a plain "years" count has no way to tell the difference
 * between the two, so the mistake would present as a region quietly re-running centuries it had
 * already run.
 *
 * <p>Spans are computed on the server thread, where the persisted baseline is readable, and handed
 * to the worker along with the seed (§S5.2). A worker never derives its own baseline.
 */
public record CatchUpSpan(int fromYear, int toYear) {
	public CatchUpSpan {
		if (toYear < fromYear) {
			throw new IllegalArgumentException("a region cannot be caught up from year " + fromYear
					+ " back to " + toYear + "; the world clock went backwards");
		}
	}

	/** A region with nothing to run: the world is in the same year it was last simulated to. */
	public static CatchUpSpan none(int year) {
		return new CatchUpSpan(year, year);
	}

	/** How many years this pass has to run. Zero for a region that is already up to date. */
	public int years() {
		return toYear - fromYear;
	}

	public boolean isEmpty() {
		return toYear == fromYear;
	}

	@Override
	public String toString() {
		return fromYear + ".." + toYear;
	}
}
