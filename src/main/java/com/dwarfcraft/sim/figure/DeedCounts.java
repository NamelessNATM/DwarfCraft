package com.dwarfcraft.sim.figure;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a figure has done, as tallies rather than as a list of everything they did.
 *
 * <p>A figure's deeds are bounded by how many <em>kinds</em> of deed exist, not by how long they
 * lived — a captain who fought two hundred battles stores one number, not two hundred references.
 * That is the difference between a record whose size is a function of world age and one whose size
 * is a function of the ruleset, and §S8.1 leans on the second: regions evict, so RAM is not the
 * problem, but a per-figure list that only grows would put the disk problem straight back.
 *
 * <p>This is not a claim that individual deeds do not matter. Events are referenceable records and
 * are persisted as such (§S6.1); an event names its participants, so "which battles was she in" is
 * answered by the event ledger reading forward, not by every figure carrying a reverse index for a
 * question almost nobody asks about almost every figure.
 *
 * <p>Immutable. {@link #plus} returns a new value, so a stored {@link Figure} can never be mutated
 * out from under a caller holding it.
 */
public record DeedCounts(Map<Identifier, Integer> counts) {
	public static final DeedCounts EMPTY = new DeedCounts(Map.of());

	/**
	 * The ceiling on one tally. Not a design statement about how much anyone can do — it is what
	 * makes {@link #plus} incapable of wrapping an int into a negative deed count.
	 */
	public static final int MAX_COUNT = 1_000_000_000;

	public DeedCounts {
		Objects.requireNonNull(counts, "counts");

		for (Map.Entry<Identifier, Integer> entry : counts.entrySet()) {
			Objects.requireNonNull(entry.getKey(), "deed");
			checkCount(entry.getKey(), entry.getValue());
		}

		counts = Map.copyOf(counts);
	}

	/** A tally of one kind of deed. */
	public static DeedCounts of(Identifier deed, int count) {
		return EMPTY.plus(deed, count);
	}

	/** How many times this figure did {@code deed}. Zero for a deed they never did. */
	public int count(Identifier deed) {
		return counts.getOrDefault(Objects.requireNonNull(deed, "deed"), 0);
	}

	/** Every kind of deed with a non-zero tally, sorted. Encoding order, and display order. */
	public List<Identifier> kinds() {
		List<Identifier> kinds = new ArrayList<>(counts.keySet());
		kinds.sort(null);
		return List.copyOf(kinds);
	}

	/** Every deed of every kind, summed. */
	public long total() {
		long total = 0;

		for (int count : counts.values()) {
			total += count;
		}

		return total;
	}

	public boolean isEmpty() {
		return counts.isEmpty();
	}

	/**
	 * This tally with {@code count} more of {@code deed}. Adding zero returns this value unchanged;
	 * a negative count is a caller bug rather than an undo, because nothing un-does a deed.
	 */
	public DeedCounts plus(Identifier deed, int count) {
		Objects.requireNonNull(deed, "deed");

		if (count < 0) {
			throw new IllegalArgumentException("deed count must not be negative, got " + count
					+ " for " + deed + "; deeds are not undone");
		}

		if (count == 0) {
			return this;
		}

		Map<Identifier, Integer> merged = new HashMap<>(counts);
		int total = merged.getOrDefault(deed, 0) + count;
		checkCount(deed, total);
		merged.put(deed, total);
		return new DeedCounts(merged);
	}

	/** The two tallies added kind by kind. */
	public DeedCounts plus(DeedCounts other) {
		DeedCounts merged = this;

		for (Identifier deed : other.kinds()) {
			merged = merged.plus(deed, other.count(deed));
		}

		return merged;
	}

	/**
	 * Sorted, so that two equal tallies built in different orders print identically. Equality is the
	 * record's own, over the map, and does not depend on this.
	 */
	@Override
	public String toString() {
		Map<Identifier, Integer> sorted = new LinkedHashMap<>();

		for (Identifier deed : kinds()) {
			sorted.put(deed, counts.get(deed));
		}

		return sorted.toString();
	}

	private static void checkCount(Identifier deed, Integer count) {
		Objects.requireNonNull(count, "count");

		if (count <= 0 || count > MAX_COUNT) {
			throw new IllegalArgumentException("deed count " + count + " for " + deed
					+ " is outside 1.." + MAX_COUNT
					+ "; a deed nobody did is written as no entry at all");
		}
	}
}
