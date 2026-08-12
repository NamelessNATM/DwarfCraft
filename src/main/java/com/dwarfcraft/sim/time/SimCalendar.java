package com.dwarfcraft.sim.time;

/**
 * The calendar the simulation reads game time through.
 *
 * <p>History is written in years (§S7.3) and Minecraft counts ticks, so exactly one place converts
 * between them. Everything that needs to know what year it is asks here; nothing divides by 24000
 * on its own, because a second definition of a year is a save-visible disagreement about when
 * things happened.
 *
 * <p><b>What this counts is years played, not what year it is.</b> A world created with centuries of
 * pre-history behind it (§A9) starts in year {@code preHistoryYears}, so the current year is that
 * plus this — and {@link WorldAge#currentYear} is the only place that addition happens. Asking here
 * for the current year would give a five-hundred-year-old world the answer zero on its first day,
 * and date every record written that day to the beginning of history.
 *
 * <p>Year zero is where history starts ({@link WorldAge#FIRST_YEAR}), and it is the baseline of a
 * region nobody has simulated: a region entered for the first time long into a save owes the years
 * since history began, not since it was approached.
 *
 * <p>These constants are load-bearing for save contents. Changing one re-dates every region's
 * baseline and every birth year already written down, so it is a migration and not a tuning knob.
 */
public final class SimCalendar {
	public static final long TICKS_PER_DAY = 24_000L;
	public static final int DAYS_PER_MONTH = 28;
	public static final int MONTHS_PER_YEAR = 12;
	public static final int DAYS_PER_YEAR = DAYS_PER_MONTH * MONTHS_PER_YEAR;
	public static final long TICKS_PER_YEAR = TICKS_PER_DAY * DAYS_PER_YEAR;

	private SimCalendar() {
	}

	/**
	 * The year the world is in at {@code gameTime}.
	 *
	 * <p>An int because years are what records store, and the tick counter would have to run for
	 * longer than any save ever will to overflow one: {@link Integer#MAX_VALUE} years is some
	 * {@code 1.6e16} ticks. Negative game time is not a case the world has, and is refused rather
	 * than floored into a year before the world existed.
	 */
	public static int yearOf(long gameTime) {
		if (gameTime < 0) {
			throw new IllegalArgumentException("game time cannot be negative, got " + gameTime);
		}

		return (int) (gameTime / TICKS_PER_YEAR);
	}

	/** Days elapsed since world creation. */
	public static long dayOf(long gameTime) {
		if (gameTime < 0) {
			throw new IllegalArgumentException("game time cannot be negative, got " + gameTime);
		}

		return gameTime / TICKS_PER_DAY;
	}
}
