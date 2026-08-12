package com.dwarfcraft.sim.sizing;

/**
 * Roughly how long founding will take, as a band.
 *
 * <p><b>A band because there is nothing to measure yet.</b> {@code AnnualPass.standard()} runs no
 * steps, so a founding today costs almost nothing and a stopwatch would report a number that is
 * wrong by whatever the History system eventually costs. A precise-looking figure derived from that
 * would be fiction, and worse, a fiction that invites maintenance: a constant pinned by a benchmark
 * does not fail loudly when the truth moves, it fails as a number, and the number gets updated to
 * make the build green.
 *
 * <p>A band is honest about its own precision and cannot be quietly re-tuned into agreement. When
 * there is a real pass to time, these become numbers.
 *
 * <p>The thresholds are scope-years — one year run over one scope, the same unit the founding's
 * progress bar counts in, so a world's band moves with the work the founding actually does rather
 * than with either dial alone. They are calibrated against §S7.1b's two stated reference points: a
 * modest world founds in seconds, and a 200-player configuration founds in minutes.
 */
public enum GenerationTime {
	/** Seconds. A Small or Medium world at a normal pre-history: the common case. */
	SECONDS("a few seconds"),

	/** Minutes. §S7.1b's 200-player reference point lands here. */
	MINUTES("a few minutes"),

	/** Tens of minutes. Large, crowded and centuries deep — the corner §S7.1c names. */
	TENS_OF_MINUTES("tens of minutes");

	private static final int SECONDS_CEILING = 100_000;

	private static final int MINUTES_CEILING = 1_000_000;

	private final String description;

	GenerationTime(String description) {
		this.description = description;
	}

	/** The band a founding of {@code scopeYears} falls in. */
	public static GenerationTime forScopeYears(long scopeYears) {
		if (scopeYears < SECONDS_CEILING) {
			return SECONDS;
		}

		return scopeYears < MINUTES_CEILING ? MINUTES : TENS_OF_MINUTES;
	}

	/** As the menu prints it. Deliberately vague; see the class note. */
	public String description() {
		return description;
	}
}
