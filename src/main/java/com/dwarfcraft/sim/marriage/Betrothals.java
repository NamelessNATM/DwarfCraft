package com.dwarfcraft.sim.marriage;

import java.util.ArrayList;
import java.util.List;

/**
 * The scheduled store §3.1 needs: where a match waits between the pass that made it and the pass
 * that honours it.
 *
 * <p><b>The queue is world state, not figure state.</b> Nothing about a pending match is written on
 * either party, for the reason the link store is not held in a region (§S6.2): a region is
 * evictable, and a match whose record lived on the people in it would last exactly as long as the
 * resident set. A couple matched in one pass and married in the next can be evicted between the two,
 * and the promise has to outlive that: neither of them owns the fact that they are promised.
 *
 * <p>Two implementations, the same shape the link store has: {@link MarriageBook} is what a region's
 * pass writes into, and {@link MarriageQueue} is what the commit stage installs it into.
 */
public interface Betrothals {
	/**
	 * Records a match. Idempotent per pair: a pass run twice over the same year schedules one
	 * marriage, and the earlier record is the one that survives — a second write claiming a later
	 * due year would push a marriage back by being retried.
	 */
	void schedule(PendingMarriage match);

	/** Every match waiting, in the order they were scheduled. */
	List<PendingMarriage> all();

	/**
	 * Forgets the match for {@code pair}, and answers whether there was one.
	 *
	 * <p>The finalisation's half of §3.1, and the only removal there is. A promise is spent by the
	 * pass it was owed to whether or not it became a marriage: a match that failed its re-validation
	 * is not retried next year, because the pair it named no longer exists in the state that made it
	 * — one of them is dead, or elsewhere, or married to somebody else — and a queue that kept it
	 * would be a scheduler quietly waiting for the world to change back.
	 *
	 * <p>Not a tombstone. The record of a marriage is the link the finalisation writes, and the
	 * record of one that did not happen is that no link exists; this row was only ever the
	 * scheduling, and the ledger it would be a deletion from is the relation store, not this
	 * (§3.1, {@link MarriageQueueData}).
	 */
	boolean drop(PendingMarriage.Pair pair);

	/**
	 * Every match owed by {@code year} — due in it, or in a year the asking scope has already run.
	 *
	 * <p><b>{@code year} is the asking scope's, never the world's</b> (§A2). A region catching up at
	 * year 40 finalises what it proposed in 39 while global history sits at 300, and the same store
	 * asked by the same code at both tiers answers each of them about its own clock. There is no
	 * other year available here to get this wrong with.
	 *
	 * <p><b>Owed by rather than owed in, and the difference never arises.</b> A scope drains in its
	 * own order, one year at a time, so a row is met in exactly the year it came due. The inequality
	 * is what happens if that ever stops being true: a match a scope somehow stepped over is still
	 * owed, because nothing in §3.1 expires a promise — the re-validation is what disposes of one
	 * the world has moved past, and it can only do that if the row reaches it.
	 *
	 * <p>Defaulted over {@link #all()} rather than implemented per tier, because the two tiers
	 * disagreeing about what is due would be a marriage that happens in a region's pass and not in
	 * the world's, or the reverse. Both stores hold a year of matches (§3.1), so the filter is over
	 * a short list.
	 */
	default List<PendingMarriage> dueBy(int year) {
		List<PendingMarriage> owed = new ArrayList<>();

		for (PendingMarriage match : all()) {
			if (match.dueIn() <= year) {
				owed.add(match);
			}
		}

		return List.copyOf(owed);
	}

	/** A scope that schedules nothing. What a tier with no store answers, rather than a null. */
	static Betrothals none() {
		return new Betrothals() {
			@Override
			public void schedule(PendingMarriage match) {
			}

			@Override
			public List<PendingMarriage> all() {
				return List.of();
			}

			@Override
			public boolean drop(PendingMarriage.Pair pair) {
				return false;
			}
		};
	}
}
