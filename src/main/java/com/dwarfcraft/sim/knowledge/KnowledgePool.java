package com.dwarfcraft.sim.knowledge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What one person believes they know: a mask per branch of the tree (§2.5, §S1).
 *
 * <p><b>The shape is the grant's shape, repeated.</b> A grant is one category and one mask, and a
 * pool is the union of every grant its holder ever took — so reading is an OR and nothing else, and
 * a pool of ten branches is ten ints. That is the whole reason knowledge is discrete and the tree
 * is branched (see {@link KnowledgeCategory#CAPACITY}); a graded or flat model would need a per-flag
 * record and would make reading a merge rather than an OR.
 *
 * <p><b>Immutable.</b> {@link #with} returns a new pool rather than mutating this one, for the
 * reason every other value in the sim is immutable: pools are read during rendering, dialogue and
 * narration, and a pool that could change under a reader mid-fold would make two questions asked in
 * one tick disagree. The store ({@link KnowledgePoolData}) is what holds the current one per figure.
 *
 * <p><b>A category is never held at zero.</b> Knowing nothing about surgery and never having heard
 * of surgery are the same state, and two encodings of one state is a save whose bytes depend on
 * what a reader once nearly learned.
 *
 * <p>Bits with no flag behind them are kept, not dropped. A pack that removes a flag leaves readers
 * holding a bit nothing resolves; re-adding the flag makes them know it again, which is correct —
 * the bit is authored (see {@link KnowledgeFlag}), so it is the same fact it always was.
 * {@link #flags} answers with what the tree still declares.
 */
public record KnowledgePool(Map<KnowledgeCategory, Integer> held) {
	/** Someone who has read nothing. Not an absence: an unread reader has a pool, and it is empty. */
	public static final KnowledgePool EMPTY = new KnowledgePool(Map.of());

	/**
	 * Stored as the grants it is made of, because that is what it is: one entry per category, and
	 * a pool with two entries for one branch is a merge that never happened.
	 */
	public static final Codec<KnowledgePool> CODEC = KnowledgeGrant.CODEC.listOf()
			.validate(KnowledgePool::oneEntryPerCategory)
			.xmap(KnowledgePool::of, KnowledgePool::grants);

	public KnowledgePool {
		held = Map.copyOf(Objects.requireNonNull(held, "held"));

		held.forEach((category, mask) -> {
			Objects.requireNonNull(category, "category");

			if (mask == 0) {
				throw new IllegalArgumentException("pool holds " + category + " at zero; a branch "
						+ "nobody knows anything of is a branch the pool does not name (§2.5)");
			}
		});
	}

	/** The pool holding exactly {@code grants}, which may name a category more than once. */
	public static KnowledgePool of(List<KnowledgeGrant> grants) {
		Map<KnowledgeCategory, Integer> held = new LinkedHashMap<>();

		for (KnowledgeGrant grant : Objects.requireNonNull(grants, "grants")) {
			held.merge(grant.category(), grant.mask(), (existing, added) -> existing | added);
		}

		return new KnowledgePool(held);
	}

	/**
	 * This pool with {@code grant} taken. Returns {@code this} when every bit was already held, so
	 * a caller can tell "read it again" from "learned something" without a second lookup, and so
	 * re-reading a book never marks the store dirty.
	 */
	public KnowledgePool with(KnowledgeGrant grant) {
		Objects.requireNonNull(grant, "grant");

		int already = mask(grant.category());
		int now = already | grant.mask();

		if (now == already) {
			return this;
		}

		Map<KnowledgeCategory, Integer> merged = new HashMap<>(held);
		merged.put(grant.category(), now);

		return new KnowledgePool(merged);
	}

	/** Everything this pool holds and everything {@code other} does. */
	public KnowledgePool with(KnowledgePool other) {
		KnowledgePool merged = this;

		for (KnowledgeGrant grant : Objects.requireNonNull(other, "other").grants()) {
			merged = merged.with(grant);
		}

		return merged;
	}

	/** What is held of {@code category}, as bits. Zero for a branch this reader knows none of. */
	public int mask(KnowledgeCategory category) {
		return held.getOrDefault(Objects.requireNonNull(category, "category"), 0);
	}

	/** Whether this reader knows {@code flag}. The question §S1's dialogue gate asks. */
	public boolean holds(KnowledgeFlag flag) {
		Objects.requireNonNull(flag, "flag");
		return (mask(flag.category()) & flag.mask()) != 0;
	}

	/** Whether everything {@code grant} teaches is already held — a book with nothing left in it. */
	public boolean holds(KnowledgeGrant grant) {
		Objects.requireNonNull(grant, "grant");
		return (mask(grant.category()) & grant.mask()) == grant.mask();
	}

	/** Every branch this reader knows anything of, in id order. */
	public List<KnowledgeCategory> categories() {
		List<KnowledgeCategory> categories = new ArrayList<>(held.keySet());
		categories.sort(Comparator.comparing(KnowledgeCategory::id));
		return List.copyOf(categories);
	}

	/** What is held, as one grant per branch, in id order so an unchanged pool encodes alike. */
	public List<KnowledgeGrant> grants() {
		return categories().stream()
				.map(category -> new KnowledgeGrant(category, held.get(category)))
				.toList();
	}

	/**
	 * Everything held that {@code tree} still declares, in category and then bit order — what a
	 * command, a tooltip or a conversation says out loud (legibility).
	 */
	public List<KnowledgeFlag> flags(KnowledgeFlags tree) {
		Objects.requireNonNull(tree, "tree");
		return grants().stream().flatMap(grant -> tree.granted(grant).stream()).toList();
	}

	/** How many facts are held, whether or not the tree still declares them. */
	public int size() {
		return held.values().stream().mapToInt(Integer::bitCount).sum();
	}

	public boolean isEmpty() {
		return held.isEmpty();
	}

	@Override
	public String toString() {
		return "KnowledgePool" + grants();
	}

	/**
	 * Rejected on the way in rather than merged: two entries for one branch on disk is a file two
	 * writers disagreed about, and silently OR-ing them would pick an answer neither wrote.
	 */
	private static DataResult<List<KnowledgeGrant>> oneEntryPerCategory(List<KnowledgeGrant> grants) {
		Set<KnowledgeCategory> seen = new HashSet<>(grants.size());

		for (KnowledgeGrant grant : grants) {
			if (!seen.add(grant.category())) {
				return DataResult.error(() -> "pool names " + grant.category() + " twice; a pool "
						+ "holds one mask per branch (§2.5)");
			}
		}

		return DataResult.success(grants);
	}
}
