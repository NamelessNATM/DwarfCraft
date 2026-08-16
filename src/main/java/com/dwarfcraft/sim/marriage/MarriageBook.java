package com.dwarfcraft.sim.marriage;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * {@link Betrothals} held in memory: what a region's pass schedules into, and what the commit stage
 * reads out of on its way to {@link MarriageQueueData}.
 *
 * <p>Keyed by pair, so proposing the same match twice keeps the first record — a region regenerated
 * from its seed produces the identical queue rather than a doubled one, which is the same property
 * {@link com.dwarfcraft.sim.figure.RelationBook} has and for the same reason (§S4.5).
 *
 * <p>Scratch, and sized like it: a region's pass holds at most one match per site per year.
 */
public final class MarriageBook implements Betrothals {
	private final Map<PendingMarriage.Pair, PendingMarriage> matches = new LinkedHashMap<>();

	public MarriageBook() {
	}

	@Override
	public void schedule(PendingMarriage match) {
		Objects.requireNonNull(match, "match");
		matches.putIfAbsent(match.pair(), match);
	}

	@Override
	public List<PendingMarriage> all() {
		return List.copyOf(matches.values());
	}

	@Override
	public boolean drop(PendingMarriage.Pair pair) {
		Objects.requireNonNull(pair, "pair");
		return matches.remove(pair) != null;
	}

	public int size() {
		return matches.size();
	}

	@Override
	public String toString() {
		return "MarriageBook[" + matches.size() + " pending]";
	}
}
