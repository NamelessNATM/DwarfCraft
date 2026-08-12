package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.time.SimCalendar;

/**
 * The harness clock: a bare tick counter plus the calendar the simulation reads it through.
 *
 * <p>Stands in for the tick counter the sim derives from {@code level.getGameTime()}. Tests move it
 * in days and years because that is the scale simulation systems are tuned at; nothing here spins
 * a real game loop, so a century costs the same as a tick.
 *
 * <p>Years, days and months are zero-based, and the clock starts at tick 0 — assertions read
 * {@code year() == 3} rather than off-by-one calendar arithmetic. Time only moves forward:
 * rewinding would let a test observe a state the sim can never be in.
 */
public final class SimClock {
	// Mirrored from the production calendar rather than restated: a harness that measured years
	// differently from the sim would let a test pass on a year the server does not have.
	public static final long TICKS_PER_DAY = SimCalendar.TICKS_PER_DAY;
	public static final int DAYS_PER_MONTH = SimCalendar.DAYS_PER_MONTH;
	public static final int MONTHS_PER_YEAR = SimCalendar.MONTHS_PER_YEAR;
	public static final int DAYS_PER_YEAR = SimCalendar.DAYS_PER_YEAR;
	public static final long TICKS_PER_YEAR = SimCalendar.TICKS_PER_YEAR;

	private long tick;

	/** Ticks since world creation. This is the value systems see. */
	public long tick() {
		return tick;
	}

	public long year() {
		return tick / TICKS_PER_YEAR;
	}

	/** Day within the year, 0 to {@link #DAYS_PER_YEAR} - 1. */
	public int dayOfYear() {
		return (int) (tick % TICKS_PER_YEAR / TICKS_PER_DAY);
	}

	public int month() {
		return dayOfYear() / DAYS_PER_MONTH;
	}

	public int dayOfMonth() {
		return dayOfYear() % DAYS_PER_MONTH;
	}

	/** Ticks elapsed within the current day. */
	public long tickOfDay() {
		return tick % TICKS_PER_DAY;
	}

	/** Total days since world creation. */
	public long totalDays() {
		return tick / TICKS_PER_DAY;
	}

	void set(long tick) {
		if (tick < this.tick) {
			throw new IllegalArgumentException("clock cannot run backwards: at " + this.tick
					+ ", asked for " + tick);
		}

		this.tick = tick;
	}

	static long requireNonNegative(long amount, String what) {
		if (amount < 0) {
			throw new IllegalArgumentException(what + " must be non-negative, got " + amount);
		}

		return amount;
	}

	@Override
	public String toString() {
		return "year " + year() + " month " + month() + " day " + dayOfMonth() + " (tick " + tick + ")";
	}
}
