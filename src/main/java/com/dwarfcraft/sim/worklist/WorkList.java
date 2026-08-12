package com.dwarfcraft.sim.worklist;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * One named list as it stood in one year, in one scope (§A3).
 *
 * <p>Immutable, and rebuilt rather than edited. A stage holding last year's list holds last year's
 * list — it cannot be changed underneath by a promotion happening this year, which is what makes
 * "membership is derived at rebuild time" a property of the type rather than a rule to remember.
 *
 * <p>Order is the order the producer emitted, and is deliberately not sorted here: §A5 shuffles
 * every list inside a seeded scope before the stages read it, and a list that arrived pre-sorted
 * would hide the bias that shuffle exists to remove rather than remove it.
 */
public record WorkList<T>(WorkListKey<T> key, List<T> members) {
	public WorkList {
		Objects.requireNonNull(key, "key");
		members = List.copyOf(members);
		Set<T> seen = new HashSet<>(members.size());

		for (T member : members) {
			if (!key.member().isInstance(member)) {
				throw new IllegalArgumentException(key + " holds " + key.member().getSimpleName()
						+ " but was given a " + member.getClass().getSimpleName());
			}

			if (!seen.add(member)) {
				// Twice on the list is twice through the actor step: one figure acting two years'
				// worth in one year, which reads as a fast life rather than as a duplicated entry.
				throw new IllegalArgumentException(member + " appears twice on " + key);
			}
		}
	}

	public static <T> WorkList<T> empty(WorkListKey<T> key) {
		return new WorkList<>(key, List.of());
	}

	public int size() {
		return members.size();
	}

	public boolean isEmpty() {
		return members.isEmpty();
	}

	public boolean contains(T member) {
		return members.contains(member);
	}

	@Override
	public String toString() {
		return key + members.toString();
	}
}
