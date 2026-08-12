package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListSnapshot;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The work-lists of one pass, as the stages of that pass see them (§A3, §A4).
 *
 * <p>One year's lists are built by the build stages, shuffled by the shuffle stage, and read by
 * everything after. That is three writes and many reads inside one pass, which is why this is a
 * holder rather than an immutable snapshot — but the writes are package-private, so a stage
 * declared outside this package can read the lists and cannot rebuild or reorder them. Membership
 * is the producers' business (§A3); a stage that could edit a list would be assigning membership,
 * which is the thing rebuilding exists to replace.
 *
 * <p>Lives for one pass and is discarded with it. Nothing carries a list into the next year.
 */
public final class YearLists {
	private final Map<Identifier, WorkList<?>> lists = new LinkedHashMap<>();

	YearLists() {
	}

	/** Adds everything a build stage produced. A rebuilt list replaces the one under its name. */
	void install(WorkListSnapshot snapshot) {
		for (WorkList<?> list : snapshot.lists()) {
			lists.put(list.key().id(), list);
		}
	}

	/**
	 * Shuffles every list in place (§A5).
	 *
	 * <p>Every list, not the actor lists: whoever sits early always acting first is a bias whatever
	 * is on the list, and three hundred years of it compounds into low-ordinal sites and figures
	 * quietly dominating history.
	 */
	void shuffleAll(RandomSource random) {
		for (Map.Entry<Identifier, WorkList<?>> entry : lists.entrySet()) {
			entry.setValue(shuffled(entry.getValue(), random));
		}
	}

	/** The lists built so far this pass. Before the build phase this is empty, which is honest. */
	public Set<Identifier> built() {
		return Collections.unmodifiableSet(lists.keySet());
	}

	public boolean has(WorkListKey<?> key) {
		return lists.containsKey(Objects.requireNonNull(key, "key").id());
	}

	/**
	 * The list for {@code key}.
	 *
	 * @throws IllegalArgumentException if it was not built this pass — either nothing consumes it,
	 *         or the stage asking runs before the stage that builds it
	 */
	public <T> WorkList<T> get(WorkListKey<T> key) {
		Objects.requireNonNull(key, "key");
		WorkList<?> list = lists.get(key.id());

		if (list == null) {
			throw new IllegalArgumentException("work-list " + key + " has not been built this pass; "
					+ "built so far: " + lists.keySet() + ". Either nothing consumes it (§A3) or the "
					+ "stage reading it runs before the build phase (§A4)");
		}

		@SuppressWarnings("unchecked")
		WorkList<T> typed = (WorkList<T>) list;
		return typed;
	}

	private static <T> WorkList<T> shuffled(WorkList<T> list, RandomSource random) {
		if (list.size() < 2) {
			return list;
		}

		List<T> members = new ArrayList<>(list.members());

		// Fisher-Yates against the stage's own stream, so the order is a pure function of
		// (region, year, stage) and identical on a replay (§S5.3).
		for (int i = members.size() - 1; i > 0; i--) {
			int j = random.nextInt(i + 1);
			T swapped = members.get(i);
			members.set(i, members.get(j));
			members.set(j, swapped);
		}

		return new WorkList<>(list.key(), members);
	}

	@Override
	public String toString() {
		return "YearLists" + lists.keySet();
	}
}
