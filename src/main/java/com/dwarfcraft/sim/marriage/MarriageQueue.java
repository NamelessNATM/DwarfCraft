package com.dwarfcraft.sim.marriage;

import java.util.List;
import java.util.Objects;

/**
 * The world's marriage queue (§3.1): the global tier of {@link Betrothals}, and what a region's
 * {@link MarriageBook} becomes when the commit stage installs it.
 *
 * <p><b>It resolves no figures, for the reason the link store does not (§S2.3).</b> A match names
 * two ids and nothing here asks whether either of them is recorded, alive or in a loaded region. The
 * finalisation asks all three, from the scope it runs in, in the year it runs — which is where §3.1
 * puts the question and is the whole reason the gap is safe.
 *
 * <p>Cheap to build: it wraps the already-loaded records. Callers make one per use rather than
 * holding it across ticks. Server thread only.
 */
public final class MarriageQueue implements Betrothals {
	private final MarriageQueueData data;

	public MarriageQueue(MarriageQueueData data) {
		this.data = Objects.requireNonNull(data, "data");
	}

	/** Schedules a match made by the live clock. Idempotent per pair, like every other write. */
	@Override
	public void schedule(PendingMarriage match) {
		install(match);
	}

	/**
	 * Installs a match produced by a generation pass, and answers whether it was new.
	 *
	 * <p>Keyed rather than appended, so a region generated twice recognises what the first pass
	 * scheduled rather than queueing it again (§S4.5). The boolean is for the commit report: a
	 * re-commit and a century that made twice as many matches should not read the same.
	 */
	public boolean install(PendingMarriage match) {
		Objects.requireNonNull(match, "match");

		if (data.contains(match.pair())) {
			return false;
		}

		data.put(match);
		return true;
	}

	/** Every match waiting, whatever year it is owed in. */
	@Override
	public List<PendingMarriage> all() {
		return data.entries();
	}

	/** Forgets a match the finalisation has spent (§3.1). */
	@Override
	public boolean drop(PendingMarriage.Pair pair) {
		Objects.requireNonNull(pair, "pair");
		return data.remove(pair);
	}

	/** How many matches the world is holding. */
	public int size() {
		return data.size();
	}
}
