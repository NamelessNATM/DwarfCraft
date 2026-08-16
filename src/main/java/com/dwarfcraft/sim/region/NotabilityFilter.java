package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.Deeds;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.region.GeneratedRegion.PendingFigure;

import net.minecraft.resources.Identifier;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Which of a region's generated people are worth recording (§S7.4).
 *
 * <p>The pass simulated everyone — it has to, since you cannot know who left a trace without
 * running them (§S7.4) — and this is where the rest are dropped. Dropped is not deleted: those
 * people were never minted, so their headcount is still sitting in the site's statistical pool
 * (§S3.1). Nobody is removed from the world here; some of them merely never acquire a name.
 *
 * <p><b>Why the commit step and not the simulation.</b> Filtering during the pass would mean
 * deciding a person is unremarkable before the years that could have made them remarkable had run,
 * and it would make the outcome depend on when the decision was taken. Filtering here reads the
 * finished region, so notability is a pure function of the pass's own outcomes, which is what keeps
 * a caught-up region reproducible (§S7.7).
 *
 * <p><b>The filter is uniform.</b> It does not know, and cannot ask, whether the years it is
 * reading were witnessed. The difference between a region lived beside and one caught up after a
 * gap does not come from a branch here — it comes from the live world minting figures through the
 * ordinary route (§S3.2) as professions are claimed, on top of whatever this kept.
 *
 * <p><b>The traces are the counter registry</b> (§S8.1). A hardcoded list here was its own second
 * registry, and the two drifted the way two lists of the same thing always do: four of its five
 * names had no writer, and the one that mattered — {@code authored_work} — was a misspelling of
 * {@link Deeds#COMPOSED_WORK}, so writing a book counted toward nothing in a mod about recorded
 * history. Reading the registry makes that class of bug unrepresentable rather than merely fixed:
 * {@code CounterProducerTest} already fails the build on a declared counter with no producer, so a
 * trace nothing writes cannot exist here either.
 */
public final class NotabilityFilter {
	/**
	 * The declared counters, read at use rather than captured.
	 *
	 * <p>A snapshot would freeze whatever the registry held when the committer was built — before
	 * the first datapack load at worst, and stale after every {@code /reload} at best — which is a
	 * filter silently selecting on the wrong table. The same reason {@code RegionTables::current} is
	 * a supplier at the pool.
	 */
	private final Supplier<? extends Collection<Identifier>> traces;

	/** Whether this filter filters at all. Set only by {@link #everyone()} (§S7.4). */
	private final boolean keepsEveryone;

	private NotabilityFilter(Supplier<? extends Collection<Identifier>> traces,
			boolean keepsEveryone) {
		this.traces = traces;
		this.keepsEveryone = keepsEveryone;
	}

	/**
	 * The filter commit runs with: every counter the loaded packs declare qualifies its holder.
	 *
	 * <p><b>Every declared counter, not a chosen subset.</b> A subset would be the hardcoded list
	 * again under another name. A counter exists because some system tallies it, and a tally is the
	 * world having written something down about a person — which is the whole of what this asks.
	 * Narrowing it is a tuning question for when there are enough counters for "notable" to mean
	 * less than "recorded at all" (Substrate open item 3), and it belongs in the data.
	 */
	public static NotabilityFilter declaredBy(Supplier<Counters> counters) {
		Objects.requireNonNull(counters, "counters");
		return new NotabilityFilter(() -> counters.get().ids(), false);
	}

	/** A filter over a fixed set of qualifying deeds. The seam a test pins an outcome through. */
	public static NotabilityFilter tracingDeeds(Set<Identifier> traces) {
		Set<Identifier> frozen = Set.copyOf(Objects.requireNonNull(traces, "traces"));
		return new NotabilityFilter(() -> frozen, false);
	}

	/**
	 * The filter that keeps everyone. What founding commits through (§S7.4).
	 *
	 * <p>Founding records every civilized region at full resolution (§S7.1), so there is nothing to
	 * decide here: a person the pass simulated is a person the world has. This exists as a filter
	 * rather than as a second commit path so that the commit stage has one shape — the same
	 * lineage closure, the same population debit, the same idempotence — and founding differs from a
	 * catch-up in what it keeps rather than in how it installs.
	 *
	 * <p>§S8.1's answer to the disk question is that the civilized area is bounded and the total is
	 * chosen at world creation, not that most of what is generated is thrown away.
	 */
	public static NotabilityFilter everyone() {
		return new NotabilityFilter(List::of, true);
	}

	/** The deeds that qualify someone on their own, as the registry reads right now. */
	public Set<Identifier> traces() {
		return Set.copyOf(traces.get());
	}

	/**
	 * Whether this person qualifies on their own account, ignoring descent.
	 *
	 * <p>Two ways in. They are alive at the end of the pass, in which case they are someone the
	 * player can walk up to and the question does not arise; or they did something the world can
	 * still point at. Everyone else lived and died in a century nobody watched, and §S8.1's answer
	 * to the disk question is to never write them down in the first place.
	 */
	public boolean leftATrace(FigureDraft draft) {
		Objects.requireNonNull(draft, "draft");

		if (keepsEveryone || draft.deathYear().isEmpty()) {
			return true;
		}

		for (Identifier trace : traces.get()) {
			if (draft.deeds().count(trace) > 0) {
				return true;
			}
		}

		return false;
	}

	/**
	 * The subset of {@code figures} to commit: everyone who left a trace, plus everyone they descend
	 * from (§S7.5), where {@code descent} is the pass's own web of links.
	 *
	 * <p><b>The lineage is read out of the links and not off the drafts</b> (§5.2). A draft says
	 * nothing about who anybody was born to, which is what keeps this closure and the marriage gate
	 * reading the same fact; the list handed in is the whole web, and everything in it that is not a
	 * parent link is ignored.
	 *
	 * <p>Ancestry closes upward before anything is minted, so a survivor's parents are kept even
	 * though they are long dead and did nothing — a living villager may have a shallow lineage,
	 * ending in someone unremarkable, but never a broken one. Only ancestors inside this region's
	 * own batch can be recovered this way; a parent generated by another region was either committed
	 * on its own account or is a well-formed absence (§S2.3), which resolution already handles.
	 *
	 * <p>Input order is preserved. Commit order decides nothing — ids are derived, not allocated —
	 * but a selection that reordered its output would make the ledger's insertion order depend on
	 * the filter, and that is the kind of difference that only shows up as a diff between two saves
	 * of the same world.
	 */
	public List<PendingFigure> select(List<PendingFigure> figures, List<Relationship> descent) {
		Objects.requireNonNull(figures, "figures");
		Objects.requireNonNull(descent, "descent");

		if (keepsEveryone) {
			// Not the general path with a permissive predicate: the closure below would still walk
			// every lineage to conclude it kept everybody, which is work proportional to a founding.
			return List.copyOf(figures);
		}

		Map<FigureId, List<FigureId>> parents = Descent.byChild(descent);
		Map<FigureId, PendingFigure> batch = new HashMap<>(figures.size());

		for (PendingFigure figure : figures) {
			batch.put(figure.draft().id(), figure);
		}

		Set<FigureId> kept = new HashSet<>();
		Deque<PendingFigure> pending = new ArrayDeque<>();

		for (PendingFigure figure : figures) {
			if (leftATrace(figure.draft()) && kept.add(figure.draft().id())) {
				pending.add(figure);
			}
		}

		while (!pending.isEmpty()) {
			PendingFigure figure = pending.removeFirst();

			for (FigureId parent : parents.getOrDefault(figure.draft().id(), List.of())) {
				PendingFigure ancestor = batch.get(parent);

				// Already kept, or not this region's to keep. The visited set is what stops a
				// malformed lineage that loops from spinning here rather than throwing.
				if (ancestor != null && kept.add(parent)) {
					pending.add(ancestor);
				}
			}
		}

		List<PendingFigure> selected = new ArrayList<>(kept.size());

		for (PendingFigure figure : figures) {
			if (kept.contains(figure.draft().id())) {
				selected.add(figure);
			}
		}

		return List.copyOf(selected);
	}

	@Override
	public String toString() {
		if (keepsEveryone) {
			return "NotabilityFilter[everyone]";
		}

		Collection<Identifier> declared = traces.get();
		List<String> names = new ArrayList<>(declared.size());

		for (Identifier trace : declared) {
			names.add(trace.toString());
		}

		names.sort(null);
		return "NotabilityFilter[alive, " + String.join(", ", names) + "]";
	}
}
