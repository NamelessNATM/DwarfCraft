package com.dwarfcraft.sim.knowledge;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded knowledge flag, and the tree they form. Immutable; a reload builds a new one rather
 * than mutating this.
 *
 * <p>The checks that make the tree a tree live here rather than in the loader, so nothing can build
 * a table around them: a branch holding more flags than a mask has bits, a bit claimed twice in one
 * category, and a flag sitting where a category already is. All three are ambiguities a mask cannot
 * survive — the first has nowhere to put the extra fact, the second makes one bit mean two facts,
 * and the third makes one token name both a fact and the branch it is granted in.
 *
 * <h2>The ceiling is a property, not an accident</h2>
 *
 * <p>A branch holds at most {@link KnowledgeCategory#CAPACITY} flags. That is a stated limit of the
 * data format rather than a consequence of the payload happening to be an {@code int} — the reason
 * runs the other way, and it is written down in {@link KnowledgeCategory}: a flat namespace would
 * need a bitset per reader and a globally stable index, so knowledge is branched, and a branch is
 * bounded so that one grant is one addressed word.
 *
 * <p>It is a hard cap on a data-driven registry, which cuts against how every other table in the mod
 * works, so a pack will find it — and what it finds must be a refusal that names the branch and the
 * fix, never a truncation. {@link #requireCategoriesFit} runs before the bit check for exactly that
 * reason: a 33rd flag necessarily collides with an existing bit, and "two flags claim bit 7" is a
 * true message that sends a pack author looking for the wrong problem.
 *
 * <p>Ids are sorted for the reason every other table in the mod sorts them: composition walks them
 * under a seeded stream, and a hash-ordered walk would give the same world a different library on a
 * different JVM.
 *
 * <p>An empty table fails. Books teach through their references (§2.5), so a world with no flags is
 * not a world without scholarship — it is a grant loop that silently does nothing, and a layer that
 * quietly stops working is exactly what §2.4 asks to be asserted against.
 */
public final class KnowledgeFlags {
	private final Map<Identifier, KnowledgeFlag> flags;
	private final List<Identifier> ids;
	private final Map<KnowledgeCategory, List<KnowledgeFlag>> byCategory;
	private final List<KnowledgeCategory> categories;

	private KnowledgeFlags(Map<Identifier, KnowledgeFlag> flags) {
		this.flags = Map.copyOf(flags);

		List<Identifier> sortedIds = new ArrayList<>(this.flags.keySet());
		sortedIds.sort(null);
		this.ids = List.copyOf(sortedIds);

		Map<KnowledgeCategory, List<KnowledgeFlag>> grouped = new LinkedHashMap<>();

		for (Identifier id : this.ids) {
			grouped.computeIfAbsent(this.flags.get(id).category(), category -> new ArrayList<>())
					.add(this.flags.get(id));
		}

		grouped.replaceAll((category, held) -> {
			held.sort(Comparator.comparingInt(KnowledgeFlag::bit));
			return List.copyOf(held);
		});

		this.byCategory = Map.copyOf(grouped);

		List<KnowledgeCategory> sortedCategories = new ArrayList<>(grouped.keySet());
		sortedCategories.sort(Comparator.comparing(KnowledgeCategory::id));
		this.categories = List.copyOf(sortedCategories);
	}

	public static KnowledgeFlags of(Map<Identifier, KnowledgeFlag> flags) {
		Objects.requireNonNull(flags, "flags");

		if (flags.isEmpty()) {
			throw new IllegalArgumentException("no knowledge flags loaded; what a book teaches is a "
					+ "flag its references point at (§2.5), so an empty tree is a grant that "
					+ "silently teaches nothing rather than an unlearned world");
		}

		// Before the bit check, and the order is load-bearing: see the class doc.
		requireCategoriesFit(flags);
		requireOneFactPerBit(flags);
		requireNoFlagOnABranch(flags);

		return new KnowledgeFlags(flags);
	}

	/**
	 * The flag registered under {@code id}, or empty. A reference stores an id (§S2.1), so a work
	 * about a flag a pack has since removed resolves to an absence and is still readable.
	 */
	public Optional<KnowledgeFlag> flag(Identifier id) {
		return Optional.ofNullable(flags.get(Objects.requireNonNull(id, "id")));
	}

	/** Every flag id, sorted. */
	public List<Identifier> ids() {
		return ids;
	}

	/** Every category the tree has flags in, sorted. */
	public List<KnowledgeCategory> categories() {
		return categories;
	}

	/** The flags of {@code category}, in bit order. Empty for a category no flag hangs off. */
	public List<KnowledgeFlag> in(KnowledgeCategory category) {
		return byCategory.getOrDefault(Objects.requireNonNull(category, "category"), List.of());
	}

	/**
	 * The flags {@code grant} teaches that this tree still declares, in bit order.
	 *
	 * <p>Bits with nothing behind them are dropped rather than reported: a pack removing a flag
	 * leaves saved grants naming it, and that is the same absence an unresolvable reference is.
	 */
	public List<KnowledgeFlag> granted(KnowledgeGrant grant) {
		Objects.requireNonNull(grant, "grant");

		return in(grant.category()).stream().filter(grant::contains).toList();
	}

	public int size() {
		return flags.size();
	}

	/**
	 * Refuses a branch with more flags in it than a mask has bits, naming the branch, the count and
	 * the way out. Loud rather than truncating: dropping the overflow would be a fact that silently
	 * stopped existing and every book teaching it silently teaching nothing, which is the failure
	 * the whole loader is written to avoid.
	 */
	private static void requireCategoriesFit(Map<Identifier, KnowledgeFlag> flags) {
		Map<KnowledgeCategory, Integer> counts = new HashMap<>();

		for (KnowledgeFlag flag : flags.values()) {
			counts.merge(flag.category(), 1, Integer::sum);
		}

		counts.forEach((category, count) -> {
			if (count > KnowledgeCategory.CAPACITY) {
				throw new IllegalArgumentException(category + " holds " + count + " flags; a branch "
						+ "holds " + KnowledgeCategory.CAPACITY + " (§2.5), because a grant is one "
						+ "mask addressed to one branch and a mask is that wide. This is a stated "
						+ "limit of the format, not a bug to work around: split the branch — move "
						+ "some of them under knowledge/" + category.id().getPath() + "/<sub>/ — "
						+ "and every existing grant of the flags that stayed keeps its meaning");
			}
		});
	}

	private static void requireOneFactPerBit(Map<Identifier, KnowledgeFlag> flags) {
		Map<KnowledgeCategory, Map<Integer, Identifier>> claimed = new HashMap<>();

		flags.forEach((id, flag) -> {
			Identifier clash = claimed.computeIfAbsent(flag.category(), category -> new HashMap<>())
					.putIfAbsent(flag.bit(), id);

			if (clash != null) {
				throw new IllegalArgumentException(id + " and " + clash + " both claim bit "
						+ flag.bit() + " of " + flag.category() + "; a grant is a mask (§2.5), so "
						+ "one bit is one fact and a shared bit teaches both or neither");
			}
		});
	}

	private static void requireNoFlagOnABranch(Map<Identifier, KnowledgeFlag> flags) {
		Map<Identifier, Identifier> branches = new HashMap<>();
		flags.forEach((id, flag) -> branches.putIfAbsent(flag.category().id(), id));

		for (Identifier id : flags.keySet()) {
			Identifier below = branches.get(id);

			if (below != null) {
				throw new IllegalArgumentException(id + " is both a flag and the category "
						+ below + " is granted in; one token cannot be a fact and a branch at once. "
						+ "Move it down the tree — knowledge/" + id.getPath() + "/<flag>.json");
			}
		}
	}
}
