package com.dwarfcraft.sim.region;

import java.util.OptionalInt;

/**
 * The part of a region that is not a pure function of its seed — everything eviction would lose if
 * it were not written back (§S6.3, §S6.4).
 *
 * <p><b>What dirty means, and why it is this.</b> An audit of every write path in the mod finds
 * that nothing else in a region is mutable: figures, tombstones, population pools and seed pins are
 * all global and always resident (§S6.2), and a region's generated content is derived. So a region
 * is dirty exactly when something wrote to <em>this</em> object, and nothing else can make it
 * dirty. In particular a villager dying does not: they are a record in the global ledger, which
 * eviction cannot touch. An annual pass does, because it advances {@link #lastSimulatedYear}.
 *
 * <p><b>The flag is set by the write, not inferred.</b> Every mutator here dirties in the same call
 * that changes the field, so there is no path that changes a region and forgets to say so. Adding a
 * field means adding a mutator, and the chokepoint test fails until that mutator dirties too. A
 * content diff against a re-derived pristine copy would be the alternative, and it would be a slow,
 * silent way to get the same answer wrong.
 *
 * <p>Clean is the common case and costs nothing: a clean region is dropped and re-derived (§S6.3),
 * and never appears in the save at all.
 */
public final class RegionState {
	/**
	 * The year the world starts in, and therefore the baseline for a region nobody has ever
	 * simulated: it owes its history from here, which is the span a region's founding pass runs
	 * (§S7.1). A region that has been simulated owes from its own baseline instead, which after
	 * founding is the only case there is.
	 */
	public static final int FIRST_YEAR = 0;

	private int lastSimulatedYear;
	private boolean everSimulated;
	private boolean dirty;

	/** A region that has never run an annual pass. The state of every freshly generated region. */
	public RegionState() {
	}

	/** The state a region was flushed with, as read back from the save. Loading does not dirty. */
	public static RegionState loaded(int lastSimulatedYear) {
		RegionState state = new RegionState();
		state.lastSimulatedYear = lastSimulatedYear;
		state.everSimulated = true;
		return state;
	}

	/**
	 * The last year this region ran a pass for, or empty if it never has. Empty and "year zero" are
	 * different facts: one owes its whole history, the other owes nothing.
	 */
	public OptionalInt lastSimulatedYear() {
		return everSimulated ? OptionalInt.of(lastSimulatedYear) : OptionalInt.empty();
	}

	/**
	 * The year a catch-up pass must start from: the last year this region was simulated to, or
	 * {@link #FIRST_YEAR} if it never has been.
	 *
	 * <p>This is the number item 23 exists to protect. Reading it from anywhere but here — or
	 * defaulting it to zero because the region was not resident — is how a region re-entered after
	 * eviction re-runs history it has already run.
	 */
	public int baselineYear() {
		return everSimulated ? lastSimulatedYear : FIRST_YEAR;
	}

	/** What this region owes if the world is now in {@code currentYear}. */
	public CatchUpSpan owed(int currentYear) {
		return new CatchUpSpan(baselineYear(), currentYear);
	}

	/**
	 * Records that this region has been simulated up to {@code year}, and dirties it.
	 *
	 * <p>Going backwards is refused. A pass that recomputes from an earlier baseline than the one
	 * already recorded is the §S6.4 failure: the region would run years it has already run, and the
	 * doubled outcome would be indistinguishable from history.
	 */
	public void markSimulated(int year) {
		if (everSimulated && year < lastSimulatedYear) {
			throw new IllegalArgumentException("region was simulated to year " + lastSimulatedYear
					+ " and cannot be marked back to " + year + "; it would re-run years it has run");
		}

		if (everSimulated && year == lastSimulatedYear) {
			return;
		}

		lastSimulatedYear = year;
		everSimulated = true;
		dirty = true;
	}

	/**
	 * Whether this region holds anything a drop would lose. False means the region can be released
	 * without writing anything, because re-entering it re-derives an identical one.
	 */
	public boolean isDirty() {
		return dirty;
	}

	/**
	 * Cleared by the flush that wrote this state out, and by nothing else — package-private so that
	 * no caller can quietly declare a region clean without the write having happened.
	 */
	void clearDirty() {
		dirty = false;
	}
}
