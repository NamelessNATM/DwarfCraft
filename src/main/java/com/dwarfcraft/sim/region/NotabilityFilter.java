package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.region.GeneratedRegion.PendingFigure;

import net.minecraft.resources.Identifier;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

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
 * <p><b>The contents are a placeholder</b> (Substrate open item 3). Which traces qualify someone is
 * tuning, and tuning needs something running to tune against; what is load-bearing now is that the
 * filter exists, runs here, closes lineage, and is deterministic. Expect the deed list to change.
 */
public final class NotabilityFilter {
	/**
	 * Placeholder traces. Deed ids are datapack identifiers and nothing here reads what they mean,
	 * so changing this list is a data question, not a code one.
	 */
	public static final Set<Identifier> PLACEHOLDER_TRACES = Set.of(
			Identifier.fromNamespaceAndPath("dwarfcraft", "founded_site"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "created_artifact"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "authored_work"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "held_office"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "slew_beast"));

	private final Set<Identifier> traces;

	/** Whether this filter filters at all. Set only by {@link #everyone()} (§S7.4). */
	private final boolean keepsEveryone;

	private NotabilityFilter(Set<Identifier> traces, boolean keepsEveryone) {
		this.traces = Set.copyOf(traces);
		this.keepsEveryone = keepsEveryone;
	}

	/** The filter commit runs with until open item 3 is settled. */
	public static NotabilityFilter placeholder() {
		return new NotabilityFilter(PLACEHOLDER_TRACES, false);
	}

	/** A filter over a different set of qualifying deeds. The tuning surface. */
	public static NotabilityFilter tracingDeeds(Set<Identifier> traces) {
		return new NotabilityFilter(Objects.requireNonNull(traces, "traces"), false);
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
		return new NotabilityFilter(Set.of(), true);
	}

	/** The deeds that qualify someone on their own. */
	public Set<Identifier> traces() {
		return traces;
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

		for (Identifier trace : traces) {
			if (draft.deeds().count(trace) > 0) {
				return true;
			}
		}

		return false;
	}

	/**
	 * The subset of {@code figures} to commit: everyone who left a trace, plus everyone they descend
	 * from (§S7.5).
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
	public List<PendingFigure> select(List<PendingFigure> figures) {
		Objects.requireNonNull(figures, "figures");

		if (keepsEveryone) {
			// Not the general path with a permissive predicate: the closure below would still walk
			// every lineage to conclude it kept everybody, which is work proportional to a founding.
			return List.copyOf(figures);
		}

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

			for (FigureId parent : parentsOf(figure.draft())) {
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

	private static List<FigureId> parentsOf(FigureDraft draft) {
		return draft.parentage()
				.map(parentage -> List.of(parentage.mother(), parentage.father()))
				.orElse(List.of());
	}

	@Override
	public String toString() {
		List<String> names = new ArrayList<>(traces.size());

		for (Identifier trace : traces) {
			names.add(trace.toString());
		}

		if (keepsEveryone) {
			return "NotabilityFilter[everyone]";
		}

		names.sort(null);
		return "NotabilityFilter[alive, " + String.join(", ", names) + "]";
	}
}
