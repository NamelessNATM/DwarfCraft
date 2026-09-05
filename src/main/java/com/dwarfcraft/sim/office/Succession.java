package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.EntityId;

import net.minecraft.util.RandomSource;

import java.util.Optional;

/**
 * What a scope's succession steps are handed (§60.2): the entities that declare offices, and the
 * three things {@link SuccessionPass#of} needs besides one of them.
 *
 * <h2>One seam, because there is one body</h2>
 *
 * <p>The per-civilization step and the per-site-government step run the same four steps over
 * different entities out of different stores (see {@link Polity}). <b>This is where the second store
 * stops being a second everything.</b> Both steps ask this for a {@link Polity}, hand it to the one
 * pass, and give back what the pass produced; neither holds an office table of its own, an arm of
 * its own, or a way to reach a figure that the other does not have.
 *
 * <p>The alternative was three more accessors on the scope, and it is worse for a reason that is not
 * tidiness: the office table, the figure resolver and the arms are the pass's inputs rather than the
 * world's, so a scope that declared them separately could declare two of the three and step entities
 * against a table nothing filled. Declared together, a scope either steps offices or does not.
 *
 * <h2>Nothing is stored in a {@link Polity}'s shape, and {@link #at} is why</h2>
 *
 * <p>A polity is assembled per pass out of what its entity already keeps — its roster in declaration
 * order, its headcount, the year being run — and only two of its components come from anywhere else:
 * the seats and the queue. So {@link #store} is handed a whole polity and is expected to keep that
 * pair, and {@link #at} is expected to rebuild the rest. A store that kept the year would answer a
 * catch-up at year 40 with the year it was last written in.
 *
 * <h2>The arms are the cascade, in the one scope that has the stores for it</h2>
 *
 * <p>{@link com.dwarfcraft.sim.history.CivSuccession} is the shipped implementation and it answers
 * with {@code WorldgenFill}: the declared rule of §6 for a seat something pushed, and tier 2, tier 3
 * and tier 4 for one nothing did (§7). {@link SeatFill#NOBODY} is what a scope with no offices
 * answers below, and it is a real year rather than a placeholder — it is what a polity with nobody
 * left answers, and it is the state entry 59's five-hundred-year census says every civilization ends
 * in.
 */
public interface Succession {
	/**
	 * Whether this scope steps any entity that declares offices at all.
	 *
	 * <p>Asked before the death route walks a figure's links (§5), so a scope holding no offices
	 * costs a boolean per death rather than a history read per death. The universal pass is the cheap
	 * half of the year and has to stay that way.
	 */
	boolean isEmpty();

	/**
	 * {@code entity} as the pass reads it in {@code year}, or an absence if this scope has no record
	 * of it.
	 *
	 * <p>An absence is ordinary: a work-list is built from one store and this is read from another,
	 * so an entity on the list that nothing has ever stepped is a polity that does not exist yet
	 * rather than an error.
	 */
	Optional<Polity> at(EntityId entity, int year);

	/**
	 * Stores what a pass or a route left: the seats and the queue, for this entity's next pass.
	 *
	 * <p><b>One writer, and both halves of it.</b> {@link Polity#after} is the pass's result and
	 * {@link Polity#vacate} is a route's, and they are the same kind of thing — an entity carrying a
	 * seat list and a queue that its next pass will read. A store that took only a pass could not be
	 * written to by the death route, and a route that could not write would end a tenure into a copy
	 * nobody keeps.
	 */
	void store(Polity polity);

	/** The office table the rosters' ids are resolved through. Shared across every entity (§V0.1). */
	Offices offices();

	/** How a {@link com.dwarfcraft.sim.id.FigureId} becomes a record, for the drain's one degrade. */
	SuccessionPass.Figures figures();

	/**
	 * The two arms (§6, §7), built for the pass that is about to run and carrying {@code random}.
	 *
	 * <p><b>The stream is a parameter because a scope outlives the year and a fill does not.</b>
	 * {@link SeatFill} takes no {@link RandomSource} on either arm — the pass body spends nothing,
	 * and holding one would say it might — so the fill carries the stream of the year it is stepping
	 * ({@code WorldgenFill}). A scope that captured one at construction would hand year 300 the
	 * stream year 1 was built with, which is the same mistake {@link #at} exists to prevent about the
	 * year itself.
	 *
	 * @param random the stage's own stream for this year (§S5.3), spent only where §10 says: a
	 *        multi-candidate heir pick, a multi-candidate pool, tier 3's site when the entity holds
	 *        more than one, and a minted stranger's name and age
	 */
	SeatFill arms(RandomSource random);

	/**
	 * A scope that steps no offices: it knows no entity and refuses to be written to.
	 *
	 * <p>It throws on a store rather than discarding, for {@link com.dwarfcraft.sim.history.Chronicle}'s
	 * reason: a dropped vacate is not a smaller version of the same world, it is a tenure that ended
	 * with nothing left saying so. Nothing reaches the store without {@link #at} having answered
	 * first, so arriving here means a caller invented a polity.
	 */
	static Succession none() {
		return NoSuccession.INSTANCE;
	}

	/** The empty surface. Stateless, so it is a singleton without holding any world's entities. */
	enum NoSuccession implements Succession {
		INSTANCE;

		@Override
		public boolean isEmpty() {
			return true;
		}

		@Override
		public Optional<Polity> at(EntityId entity, int year) {
			return Optional.empty();
		}

		@Override
		public void store(Polity polity) {
			throw new UnsupportedOperationException("cannot store the seats of " + polity
					+ ": this scope steps no entity that declares offices. A scope whose stages run "
					+ "the succession pass declares a succession rather than inheriting the empty "
					+ "default (§60.2)");
		}

		@Override
		public Offices offices() {
			return Offices.EMPTY;
		}

		@Override
		public SuccessionPass.Figures figures() {
			return figure -> Optional.empty();
		}

		@Override
		public SeatFill arms(RandomSource random) {
			return SeatFill.NOBODY;
		}

		@Override
		public String toString() {
			return "Succession[none]";
		}
	}
}
