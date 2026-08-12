package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.random.RandomScope;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The per-year step of a region's local history (§S7.1, §S7.3).
 *
 * <p>A region owing years runs one pass per owed year, in order, oldest first. Three hundred years
 * caught up in one go and three hundred years lived through a save run the identical loop — the
 * only difference between them is which figures survive the commit filter, and that is decided
 * elsewhere (§S7.4, §S7.5). Nothing in here knows which case it is in.
 *
 * <p><b>Streams are addressed, not allocated.</b> Each year gets a child scope named for the year
 * and each step a child of that named for the step, so a step's stream is a pure function of
 * {@code region / year / step}. Three things follow, and they are why the loop is shaped this way
 * rather than passing one stream down:
 *
 * <ul>
 * <li>Adding a step, or making an existing one draw more, cannot change any other step's output or
 * any other year's. A new History system is additive to old saves instead of re-rolling them.
 * <li>Running years 301..450 produces exactly what running 1..450 produced for those years, so an
 * evicted region resuming from its baseline (§S6.4) agrees with one that never left.
 * <li>A year is reproducible on its own, which is what makes a single suspect year debuggable
 * without replaying the centuries in front of it.
 * </ul>
 *
 * <p>Step order therefore does not affect randomness. It affects the order things are written into
 * the scratch buffer — and so the ordinals ids are derived from — which is why the step list is
 * fixed at construction and never sorted, filtered or shuffled per region.
 *
 * <p>Immutable and thread-safe: one pass instance is shared by every worker.
 */
public final class AnnualPass {
	private final List<AnnualStep> steps;

	private AnnualPass(List<AnnualStep> steps) {
		Set<String> names = new HashSet<>();

		for (AnnualStep step : steps) {
			Objects.requireNonNull(step, "step");

			if (!names.add(step.name())) {
				// Same name, same scope path, same stream: the two steps would silently draw the
				// same numbers in the same year, which reads as a correlation in the world rather
				// than as a bug in the pass.
				throw new IllegalArgumentException("two annual steps are both named '" + step.name()
						+ "'; step names are stream names and must be unique within a pass");
			}
		}

		this.steps = List.copyOf(steps);
	}

	public static AnnualPass of(AnnualStep... steps) {
		return new AnnualPass(List.of(steps));
	}

	public static AnnualPass of(List<AnnualStep> steps) {
		return new AnnualPass(steps);
	}

	/**
	 * The pass region generation actually runs: the annual cycle, at region scope (§A1).
	 *
	 * <p>The Substrate owns the loop, the scoping and the ordering; History owns what happens in a
	 * year. This pass is one step long because there is one History machine, and giving it a second
	 * top-level step would be deciding here what the cycle already decides in its stage list.
	 *
	 * <p><b>It was empty until the region tier had a scope to run over.</b> The stages, the
	 * work-lists and the shuffle all existed and all ran — over the world, and over a test harness.
	 * What a region now runs is the same twelve stages the world runs, which is the whole of §A1's
	 * claim and the reason two machines were never built.
	 */
	public static AnnualPass standard() {
		return of(new AnnualCycleStep());
	}

	/** The steps this pass runs, in the order it runs them. */
	public List<AnnualStep> steps() {
		return steps;
	}

	/**
	 * Runs every year {@code owed} covers into {@code region}, and returns how many years that was.
	 *
	 * <p>The baseline year is <em>not</em> re-run: a span of 300..450 runs 301 through 450, because
	 * 300 is the year the region has already been simulated to (§S6.4). Off by one here is the
	 * failure that doubles a year of history, and doubled history is indistinguishable from history.
	 *
	 * <p>{@code regionScope} is the region's own scope from {@link RegionGenerator}; years hang
	 * under it, so a year in one region is unrelated to the same year in another.
	 */
	public int run(RegionScratch region, RandomScope regionScope, CatchUpSpan owed) {
		Objects.requireNonNull(region, "region");
		Objects.requireNonNull(regionScope, "regionScope");
		Objects.requireNonNull(owed, "owed");

		for (int year = owed.fromYear() + 1; year <= owed.toYear(); year++) {
			runYear(region, regionScope, year);
		}

		return owed.years();
	}

	private void runYear(RegionScratch region, RandomScope regionScope, int year) {
		try (RandomScope yearScope = regionScope.push("year:" + year)) {
			for (AnnualStep step : steps) {
				try (RandomScope stepScope = yearScope.push("step:" + step.name())) {
					// The scope, not a stream drawn from it: a step that runs a machine underneath it
					// addresses its children's streams by name (§S5.3), and one shared stream would
					// make every stage's draws depend on how many the stage before it took.
					step.run(region, stepScope, year);
				}
			}
		}
	}

	@Override
	public String toString() {
		List<String> names = new ArrayList<>(steps.size());

		for (AnnualStep step : steps) {
			names.add(step.name());
		}

		return "AnnualPass" + names;
	}
}
