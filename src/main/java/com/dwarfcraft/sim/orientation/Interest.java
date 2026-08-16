package com.dwarfcraft.sim.orientation;

import java.util.Locale;

/**
 * How far a figure's interest in one {@link Attraction} axis goes.
 *
 * <p>DF's three states, kept as three rather than collapsed to a boolean: the gap between
 * {@link #ROMANCE} and {@link #MARRY} is the whole reason the marriage gate reads a flag instead of
 * a preference. <b>Only {@link #MARRY} opens a marriage</b> — the births design found DF's
 * romance-inclusive branch reachable only through a wrapper with no callers, so a figure who is
 * {@link #ROMANCE} on an axis is not a candidate on it, here or there.
 *
 * <p>Ordered from least to most, and the ordering is load-bearing nowhere: nothing compares two
 * figures' interest, because there is no scale on which one person's is greater than another's.
 */
public enum Interest {
	/** No interest on this axis. */
	UNINTERESTED,

	/** Lovers but never spouses. Reads as no on the marriage gate, which is the only reader. */
	ROMANCE,

	/** Marriage-capable, which in DF implies romance-capable as well. */
	MARRY;

	/** Whether the marriage gate may pair a figure with someone on this axis. */
	public boolean marries() {
		return this == MARRY;
	}

	/**
	 * Whether a figure would take a lover on this axis. Nothing reads this yet — the lover system
	 * is explicitly not built (§3.5 of the births design) — and it is here so that the distinction
	 * the race data already states is not one the code has to re-derive later.
	 */
	public boolean romances() {
		return this == ROMANCE || this == MARRY;
	}

	/** For figure sheets and command output once anything renders these (legibility). */
	public String translationKey() {
		return "dwarfcraft.interest." + name().toLowerCase(Locale.ROOT);
	}
}
