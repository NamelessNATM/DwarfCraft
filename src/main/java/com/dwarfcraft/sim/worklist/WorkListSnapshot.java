package com.dwarfcraft.sim.worklist;

import net.minecraft.resources.Identifier;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Every built list for one scope in one year (§A3) — what the stages of one pass consume.
 *
 * <p>This is the yearly snapshot the design turns on. It is produced by a rebuild, read by the
 * stages of that year, and thrown away; next year's is built from the durable state as it stands
 * then. Nothing carries membership across the boundary, so a figure whose actor category changed
 * during the year is on a different list next year without anything having removed them from the
 * old one.
 *
 * <p>Asking for a list nobody registered to consume throws rather than answering empty. Empty and
 * not-built are different facts — one is a region with no plotters in it, the other is a stage
 * reading a list the machine never filled — and a stage that could not tell them apart would spend
 * a century doing nothing and report it as a quiet world.
 */
public final class WorkListSnapshot {
	private final String scope;
	private final int year;

	/**
	 * The built lists, in build order. Ordered rather than {@code Map.copyOf} (§S7.7): the shuffle
	 * stage walks these in the order they arrive and draws all of them from one stream, so an
	 * iteration order salted per JVM run would hand the actors a different permutation in every
	 * process the same seed was founded in.
	 */
	private final Map<Identifier, WorkList<?>> lists;

	WorkListSnapshot(String scope, int year, Map<Identifier, WorkList<?>> lists) {
		this.scope = Objects.requireNonNull(scope, "scope");
		this.year = year;
		this.lists = new LinkedHashMap<>(lists);
	}

	/** Which scope these were built for. A tag for logs; stages do not branch on it (§A1). */
	public String scope() {
		return scope;
	}

	/** The year they were built for — the year of the pass reading them (§A2). */
	public int year() {
		return year;
	}

	/** The lists that were built, which is the lists somebody consumes. */
	public Set<Identifier> built() {
		return Collections.unmodifiableSet(lists.keySet());
	}

	/** Every built list, in the order they were built. For a caller copying them somewhere. */
	public Collection<WorkList<?>> lists() {
		return Collections.unmodifiableCollection(lists.values());
	}

	public boolean has(WorkListKey<?> key) {
		return lists.containsKey(Objects.requireNonNull(key, "key").id());
	}

	/**
	 * The list for {@code key}, typed by it.
	 *
	 * @throws IllegalArgumentException if it was not built, which means nothing declared itself a
	 *         consumer of it
	 */
	public <T> WorkList<T> get(WorkListKey<T> key) {
		Objects.requireNonNull(key, "key");
		WorkList<?> list = lists.get(key.id());

		if (list == null) {
			throw new IllegalArgumentException("work-list " + key + " was not built for " + scope
					+ " in year " + year + "; this build knows " + lists.keySet()
					+ ". A list is built when something registers as its consumer (§A3)");
		}

		if (!list.key().equals(key)) {
			throw new IllegalArgumentException("work-list " + key + " was built as " + list.key()
					+ "; two keys share a name and disagree about what is on it");
		}

		@SuppressWarnings("unchecked")
		WorkList<T> typed = (WorkList<T>) list;
		return typed;
	}

	@Override
	public String toString() {
		return "WorkListSnapshot[" + scope + ", year " + year + ", " + lists.values() + "]";
	}
}
