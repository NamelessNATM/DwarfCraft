package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.sizing.SizingConstants;

/**
 * How many conceptions one site wants this year (§4.1): a target, not a rate.
 *
 * <p><b>Capacity minus the people already tracked there, floored at zero.</b> DF derives a wanted
 * count from a site's infrastructure level, caps it, and reduces it by the historical figures the
 * site already holds. Both halves survive the translation directly, and the first one unusually
 * well: a site's capacity here is its workstation count, which §7.2 called a Minecraft number
 * standing in for a population model — and workstations <em>are</em> infrastructure, which is the
 * same kind of number DF is reading.
 *
 * <p>Two things fall out of that and neither needed tuning. Birth pressure is a function of how
 * developed a place is, so a hamlet produces a trickle and a city a stream. And it is self-limiting:
 * as tracked residents accumulate the wanted count falls to zero on its own, with no cap to pick and
 * no cooldown to tune.
 *
 * <p><b>The floor at zero is not defensive.</b> A site can hold more tracked residents than it has
 * capacity for — nothing credits a birth back into the statistical pool (§7.1, §11), and a site can
 * be re-bounded downwards — so the subtraction goes negative in ordinary play, and a negative quota
 * would be a place that wanted people removed.
 *
 * <p><b>{@link #cap} is the tuning dial and is not binding today</b> (§A10.1). It is DF's cap on the
 * wanted count, which bounds how many tracked people a settlement accumulates however large it
 * grows; with every site founded at {@link SizingConstants#WORKSTATIONS_PER_SITE} the two numbers
 * coincide, so it changes nothing until a bigger kind of settlement exists. It is here rather than
 * later because a quota with no ceiling is one nobody remembers to add.
 *
 * @param cap the most tracked residents any site is brought up to, whatever its capacity
 */
public record BirthQuota(int cap) {
	/** The shipped ceiling: one tracked resident per workstation, which is the capacity itself. */
	public static final BirthQuota STANDARD = new BirthQuota(SizingConstants.WORKSTATIONS_PER_SITE);

	public BirthQuota {
		if (cap < 0) {
			throw new IllegalArgumentException("a birth quota cap cannot be negative, got " + cap);
		}
	}

	/**
	 * How many conceptions a site of {@code capacity} holding {@code tracked} people wants.
	 *
	 * <p>{@code tracked} is the named figures living there, not the site's statistical headcount: a
	 * birth mints a figure and does not touch the pool (§7.1), so the pool is not what this quota
	 * closes against.
	 */
	public int wantedAt(int capacity, int tracked) {
		if (capacity < 0) {
			throw new IllegalArgumentException("site capacity cannot be negative, got " + capacity);
		}

		if (tracked < 0) {
			throw new IllegalArgumentException("tracked residents cannot be negative, got " + tracked);
		}

		return Math.max(0, Math.min(cap, capacity) - tracked);
	}
}
