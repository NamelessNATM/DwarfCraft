package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.figure.Liveness;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.population.CivPopulations;

import java.util.List;
import java.util.Objects;

/**
 * When a civilization is over (§S3.6.1):
 *
 * <pre>
 * dissolve iff  no roster figure is alive
 *         and   every owned population counts zero
 * </pre>
 *
 * <p><b>Two conjuncts, and nothing else.</b> No defeat term, no timer, no roll — a civilization is
 * not beaten, it runs out of people. DF's predicate is exactly this and the temptation to add to it
 * is exactly what makes extinction a scripted outcome instead of an emergent one.
 *
 * <h2>Stateless and recomputable, which is the whole reason it looks like this</h2>
 *
 * <p>This is a function of a civilization's own stored aggregates and of nothing else. Nothing
 * notifies it: no death handler decrements a counter on the civ, no site subscribes it to its
 * population, and there is no cached "last known alive" anywhere. Ask it twice in a year and it
 * answers twice; ask it of a history round-tripped through its codec and it answers the same.
 *
 * <p><b>That property is not tidiness, it is what region-on-demand needs.</b> A region founded at
 * year 40 and evicted, catching up three centuries later, has been notified of nothing that happened
 * while it was gone — so anything a civilization's liveness depended on having been told would be
 * wrong for it, and wrong in a way that only shows up in worlds nobody was watching. An
 * event-driven update would be cheaper per year and would make the answer depend on who was
 * listening. <b>Do not optimise this into one.</b>
 *
 * <h2>Alive means positively alive, and a scope that cannot see somebody does not get to bury
 * them</h2>
 *
 * <p>Liveness is read through {@link Liveness}, which answers "not dead" for anybody the asking scope
 * cannot resolve — a region's own drafts at region scope, the always-resident figure ledger at the
 * world's. That polarity is load-bearing: dissolution needs positive evidence of death for
 * <em>every</em> roster figure, so a scope holding half a world can never conclude that a
 * civilization ran out of people it could not see. It errs towards a civilization standing, which is
 * the direction a one-way latch has to err in (§S3.6.2) — a fall recorded wrongly is unrecoverable,
 * and a fall recorded a few years late is a fall recorded a few years late.
 *
 * <h2>An empty roster dissolves</h2>
 *
 * <p>"No roster figure is alive" is vacuously true of a civilization whose record names nobody, and
 * that is the reading rather than an oversight — DF's is the same, and a civilization that never had
 * a member and holds no population is not something a world should keep. Nothing in the shipped tree
 * can mint one: {@link CivFounder} seats a ruler in the same block that mints the record, so a
 * civilization is founded with a roster of one and reaches an empty one only by never having been
 * founded at all.
 */
public final class Dissolution {
	private Dissolution() {
	}

	/**
	 * Whether {@code civ} is over, as of what {@code liveness} and {@code populations} can see.
	 *
	 * <p>Asked of a civilization that has already fallen it still answers true — this is the
	 * predicate and not the pass, and the pass is what only offers it civilizations that stood in the
	 * year (§S3.6.1a's iterating arm). Keeping the two apart is what lets the predicate be
	 * recomputed at any time by anybody, which is the point of it.
	 */
	public static boolean dissolves(CivId civ, WorldHistory history, Liveness liveness,
			CivPopulations populations) {
		Objects.requireNonNull(civ, "civ");
		Objects.requireNonNull(history, "history");
		Objects.requireNonNull(liveness, "liveness");
		Objects.requireNonNull(populations, "populations");

		return noRosterFigureIsAlive(civ, history, liveness) && ownsNobody(civ, populations);
	}

	/** The first conjunct, on its own so the two are readable one at a time. */
	public static boolean noRosterFigureIsAlive(CivId civ, WorldHistory history, Liveness liveness) {
		List<FigureId> roster = history.rosterOf(civ);

		for (FigureId member : roster) {
			if (!liveness.isDead(member)) {
				return false;
			}
		}

		return true;
	}

	/**
	 * The second conjunct. Every scope answers zero today, because no civilization owns a population
	 * pool to count — see {@link CivPopulations}, where the reason lives rather than here.
	 */
	public static boolean ownsNobody(CivId civ, CivPopulations populations) {
		return populations.ownedBy(civ) == 0;
	}
}
