package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Which works a place has, as a set of ids (§2.4).
 *
 * <p><b>Ids, not items and not copies.</b> A place either has a work or does not, so holding three
 * physical copies of one book is one entry here and adding a work a place already has changes
 * nothing. How many copies exist is a fold over the copy log and is asked of {@link Library#copies}
 * — this structure cannot answer it and must not learn to, because a count kept beside the log is
 * the second answer that eventually disagrees with it.
 *
 * <p><b>Monotone.</b> Nothing is ever removed. A place that came to hold a work held it, and the
 * one thing that can unmake that — an operator removing the record itself (§2.7) — is settled
 * against the content ledger at read time by whoever resolves these ids, not by editing history
 * here.
 *
 * <p><b>Both directions are indexed, so neither question is a scan.</b> What a place holds is what
 * the copy pass draws from and what {@linkplain #size(SiteId) the generation budget reads}; which
 * places hold a work is the membership test §2.4 wants world-wide fame to be — the number of places
 * that wanted a book, rather than a replication counter, and asked without walking every shelf in
 * the world.
 *
 * <p><b>Sorted, not {@link Set#of} or {@link Set#copyOf}.</b> Those salt their iteration order per
 * JVM run, and a seeded draw over a set is only reproducible if the set orders itself the same way
 * in every process that founds the world (§S7.7). Ordering is by id, which is derived and therefore
 * stable across a region dropped and re-derived (§S6.3).
 */
public final class Holdings {
	private static final Comparator<WorkId> BY_WORK = Comparator.comparing(WorkId::uuid);
	private static final Comparator<SiteId> BY_SITE = Comparator.comparing(SiteId::uuid);

	/**
	 * Empty, and ordered the same way a populated shelf is. Not {@link Collections#emptyNavigableSet}
	 * — that one is ordered naturally, so asking it whether it holds a work casts an id to
	 * {@link Comparable} and throws. An id orders by its uuid and implements nothing.
	 */
	private static final NavigableSet<WorkId> NO_WORKS =
			Collections.unmodifiableNavigableSet(new TreeSet<>(BY_WORK));

	private static final NavigableSet<SiteId> NOWHERE =
			Collections.unmodifiableNavigableSet(new TreeSet<>(BY_SITE));

	private final SortedMap<SiteId, NavigableSet<WorkId>> bySite = new TreeMap<>(BY_SITE);
	private final SortedMap<WorkId, NavigableSet<SiteId>> byWork = new TreeMap<>(BY_WORK);

	/**
	 * {@code site} now holds {@code work}. True if this is the first time, false if it already did.
	 *
	 * <p>The return value is the deduplication made legible: a caller that wants to know whether a
	 * copy reached somewhere new reads it, and one that does not can ignore it and add the same work
	 * every year without the shelf growing.
	 */
	public boolean add(SiteId site, WorkId work) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(work, "work");

		boolean fresh = bySite.computeIfAbsent(site, at -> new TreeSet<>(BY_WORK)).add(work);
		byWork.computeIfAbsent(work, of -> new TreeSet<>(BY_SITE)).add(site);
		return fresh;
	}

	/** Whether {@code site} holds {@code work}. A probe, never a fold over what happened. */
	public boolean holds(SiteId site, WorkId work) {
		Objects.requireNonNull(work, "work");
		return at(site).contains(work);
	}

	/**
	 * What {@code site} holds, ordered by id. Empty for a place that has never had a book — and for
	 * a place the world has never heard of, which no caller has needed to tell apart.
	 */
	public NavigableSet<WorkId> at(SiteId site) {
		Objects.requireNonNull(site, "site");

		NavigableSet<WorkId> shelf = bySite.get(site);
		return shelf == null ? NO_WORKS : Collections.unmodifiableNavigableSet(shelf);
	}

	/**
	 * Which places hold {@code work}, ordered by id. The membership query, and the count §2.4 reads
	 * world-wide fame off: how many places wanted this book.
	 */
	public NavigableSet<SiteId> places(WorkId work) {
		Objects.requireNonNull(work, "work");

		NavigableSet<SiteId> holders = byWork.get(work);
		return holders == null ? NOWHERE : Collections.unmodifiableNavigableSet(holders);
	}

	/**
	 * How many distinct works {@code site} holds — the size of its collection, which is what the
	 * generation copy budget scales with (§2.4). Not how many books are in the building.
	 */
	public int size(SiteId site) {
		return at(site).size();
	}

	/** Every place that holds anything, ordered by id. Nothing in here has an empty shelf. */
	public Set<SiteId> sites() {
		return Collections.unmodifiableSet(bySite.keySet());
	}

	/** Every place's shelf, ordered, for a caller installing a whole pass at once. */
	public Map<SiteId, NavigableSet<WorkId>> bySite() {
		SortedMap<SiteId, NavigableSet<WorkId>> shelves = new TreeMap<>(BY_SITE);

		for (Map.Entry<SiteId, NavigableSet<WorkId>> entry : bySite.entrySet()) {
			shelves.put(entry.getKey(), Collections.unmodifiableNavigableSet(entry.getValue()));
		}

		return Collections.unmodifiableSortedMap(shelves);
	}
}
