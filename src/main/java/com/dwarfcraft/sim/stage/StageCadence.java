package com.dwarfcraft.sim.stage;

/**
 * How often a stage runs (§A4.3).
 *
 * <p>DF gates one stage on {@code cur_year % 10 == 0}. Generalised: a stage declares its period and
 * the machine skips it in the years between. Not everything is annual, and this is the cheapest
 * lever there is on catch-up cost — a stage at period 10 costs a tenth of three hundred years.
 *
 * <p>Due-ness is a function of the year <em>passed to the pass</em> and of nothing else (§A2), so a
 * region catching up runs the same stages in year 40 that it would have run had it never fallen
 * behind. A cadence keyed off a counter of passes, or off wall time, would make a caught-up century
 * differ from a lived one — which is the distinction the whole design refuses to have.
 *
 * @param everyYears the period; 1 is annual
 */
public record StageCadence(int everyYears) {
	/** Every year. What a stage gets unless it says otherwise. */
	public static final StageCadence ANNUAL = new StageCadence(1);

	public StageCadence {
		if (everyYears < 1) {
			throw new IllegalArgumentException("a cadence must be at least 1 year, got " + everyYears
					+ "; a stage that never runs is a stage that is not declared");
		}
	}

	/** Every {@code years} years, counted from year zero. */
	public static StageCadence every(int years) {
		return years == 1 ? ANNUAL : new StageCadence(years);
	}

	public boolean isAnnual() {
		return everyYears == 1;
	}

	/**
	 * Whether a stage on this cadence runs in {@code year}. Floored rather than remaindered, so the
	 * pattern is unbroken across year zero for a world that ever runs before it.
	 */
	public boolean isDue(int year) {
		return everyYears == 1 || Math.floorMod(year, everyYears) == 0;
	}

	@Override
	public String toString() {
		return isAnnual() ? "annual" : "every " + everyYears + " years";
	}
}
