package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.office.Polity;
import com.dwarfcraft.sim.office.Succession;
import com.dwarfcraft.sim.office.SuccessionPass;
import com.dwarfcraft.sim.office.TenureEnd;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The succession pass as the annual cycle reaches it: the body at the head of a per-entity step, and
 * the vacate at the death site (§60.2, §5).
 *
 * <h2>The interregnum is these two sitting where they sit</h2>
 *
 * <p>{@link #over} runs in the <b>step</b> phase and {@link #died} in the <b>universal</b> phase
 * after it, so a figure who dies in year {@code N} dies with that year's steps already behind them:
 * the vacate writes the seat empty and pushes it, and the first pass that can drain it is the head
 * of that entity's step in year {@code N + 1}. <b>Nothing here delays anything</b> — there is no
 * timer, no pending list and no year stamped on a queue entry. The year of vacancy DF has is
 * produced by where these two calls are, and filling at the death site would delete it silently
 * ({@link TenureEnd}).
 *
 * <h2>One body, reached from two steps</h2>
 *
 * <p>{@link PerCivStage} and {@link PerGovernmentStage} both call {@link #over} and neither does
 * anything else, which is what F2.4 recorded as owed and is the whole point of {@link Polity} being
 * the shape they agree on. A second pass for the second entity kind is the thing that could not stay
 * in step: §4.1's sort direction is counterintuitive and invisible in the output, so two bodies
 * would agree the day they were written and diverge the day one was fixed.
 *
 * <h2>What a step writes, and what it does not</h2>
 *
 * <p>It stores the seats and the queue and stops there. <b>{@link SuccessionPass#fills()} is not
 * recorded as an incumbency here</b>, and that is a finding rather than an omission:
 * {@link com.dwarfcraft.sim.history.Incumbency} is typed on a civilization, so a government's fill
 * has nowhere to be written, and a step that recorded one kind of entity's tenures and dropped the
 * other's would be exactly the divergence the one body exists to prevent. It costs nothing today
 * because the shipped arms fill nobody (§V6, §V7).
 *
 * <p><b>Nor is a promotee's office elsewhere resigned.</b> {@link SuccessionPass#of}'s reach is the
 * caller's link walk, and a civilization holds no link to the governments it founded (§S3.5.1) — so
 * a monarch crowned at the per-civ step stays mayor until that government's own step comes round,
 * which is the behaviour that overload documents for a caller with no walk yet. The walk arrives
 * with a government store, and it is one argument.
 */
final class SuccessionStep {
	private SuccessionStep() {
	}

	/**
	 * Runs the pass over each of {@code entities}, in the order the work-list holds them, and stores
	 * what each one produced.
	 *
	 * <p>An entity the scope has no polity for is skipped: a work-list is built from one store and
	 * the polity is read from another, so an id on the list that nothing has ever stepped is a
	 * polity that does not exist yet rather than an error.
	 */
	static void over(Collection<? extends EntityId> entities, StageContext context) {
		Succession succession = context.scope().succession();

		if (succession.isEmpty()) {
			return;
		}

		int year = context.year();

		for (EntityId entity : entities) {
			Optional<Polity> standing = succession.at(entity, year);

			if (standing.isEmpty()) {
				continue;
			}

			Polity polity = standing.get();
			SuccessionPass pass = SuccessionPass.of(polity, succession.offices(),
					succession.figures(), succession.arms(context.random()));

			// The year and the headcount are handed back unchanged because the store is expected to
			// keep neither: they are read off the entity again at the next at(), and a store that
			// kept this year's would answer a catch-up with the year it was last written in
			// (Succession). What crosses the boundary is the seats and the queue.
			succession.store(polity.after(pass, year, polity.population()));
		}
	}

	/**
	 * §5's first route, at the death site: every seat {@code dead} was sitting in, in every entity
	 * their links name, written empty and pushed onto that entity's queue.
	 *
	 * <p><b>Nothing is filled and no year is stamped</b> — see the class note. The walk is
	 * {@link TenureEnd#byDeath}'s and the reach is this list: a holder is not searched for in an
	 * entity the links did not name, because a route that scanned every polity in the world to find
	 * one dead king is the whole-world scan this project does not write.
	 *
	 * <p>Membership is the walk we have. DF reaches a dead figure's offices through position links
	 * on the figure; this tree ships two entity-link kinds and neither is one (§59.7), so the
	 * entities asked are the ones the figure belongs to — which is where a founder's civilization and
	 * the government of the site they were founded at both are.
	 */
	static void died(FigureId dead, StageContext context) {
		Objects.requireNonNull(dead, "dead");
		Succession succession = context.scope().succession();

		if (succession.isEmpty()) {
			// Before the history read rather than after it: the universal pass is the cheap half of
			// the year (§A7) and a scope with no offices should pay a boolean per death, not a walk.
			return;
		}

		int year = context.year();
		List<Polity> serving = new ArrayList<>();
		Set<EntityId> named = new LinkedHashSet<>();

		for (FigureEntityLink link : context.scope().history().state().linksOf(dead)) {
			// Deduplicated because the route refuses the same entity twice — two copies of one
			// entity would each vacate against a stale seat list and the second store would undo the
			// first.
			if (!link.kind().rosters() || !named.add(link.entity())) {
				continue;
			}

			succession.at(link.entity(), year).ifPresent(serving::add);
		}

		if (serving.isEmpty()) {
			return;
		}

		for (Polity vacated : TenureEnd.byDeath(dead, serving)) {
			succession.store(vacated);
		}
	}
}
