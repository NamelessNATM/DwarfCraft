package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The by-position arm of the declared-rule function (§60.4, §6, V4.3): the seat goes to somebody
 * who already holds one of the offices this one names.
 *
 * <p>The second of the two arms and the one the first falls through to. It is taken when there is
 * no departing holder to search from, and when the office does not declare hereditary succession —
 * and it is where the heir arm lands when its search comes up dry, which is why it exists before
 * the heir arm does (§1.6). An arm that was absent rather than empty would make "the heir search
 * found nobody" and "the office has no declared rule" the same event, and they are not: the first
 * has an answer here and the second is this answer.
 *
 * <h2>It admits nobody, and that is the shipped world rather than a stub</h2>
 *
 * <p>Every candidate has to hold one of {@link Office#byPosition()}, and <b>no shipped office names
 * one</b>. So the arm runs, builds an empty pool, spends no draw and answers with nobody, for every
 * seat of every entity — which is exactly what DF does for 24 of its 30 offices, where every
 * worldgen fill is the residue cascade instead (§1.2). This is the same distinction
 * {@link SeatFill#NOBODY} carries: nothing happened is an outcome, and it is not the pass failing
 * to run.
 *
 * <h2>The pool is read off the seats rather than off a roster, and it loses nobody</h2>
 *
 * <p>{@link Opening#seats()} is this entity's seats as they stand at this point in the pass, so the
 * figures holding one of the named offices are already in hand. A roster scan would reach the same
 * set by a longer road: the by-position gate refuses everybody who is not sitting in a named
 * office, so a roster walk's survivors are a subset of these seats' holders and no member of the
 * roster can pass the gate without appearing here. Reading the seats is that answer without the
 * scan — and it is read mid-pass on purpose, so somebody the drain seated three entries ago is a
 * candidate now, the way §7.2's pool filter sees them as an officeholder now.
 *
 * <p>A holder the ledger can no longer produce is skipped rather than thrown over: the drain's own
 * degrade, one table across ({@link Candidates#at}).
 *
 * <h2>The pick spends what §10 says and nothing more</h2>
 *
 * <p>One candidate is taken deterministically and <b>consumes no draw at all</b>; more than one is
 * a uniform draw over the pool, never a score and never the first eligible. That is the heir arm's
 * rule and the tiers' rule, written the same way in the third place it applies, because §11's
 * draw-count parity is a measurement across all of them: a world where every seat has exactly one
 * candidate must consume no randomness in this pass.
 */
public final class ByPositionArm {
	private ByPositionArm() {
	}

	/**
	 * Who takes {@code opening} by position, or nobody.
	 *
	 * <p>The source is the office's own ({@link Office#byPosition()}) rather than an argument: it is
	 * a declaration of the seat being filled, and a caller that could pass a different one would be
	 * a second place the rule is written.
	 *
	 * @param candidates how a seated figure becomes somebody the gate list can be asked about
	 * @param random spent only on a pool of more than one (§10.1). Required all the same, because an
	 *        arm that took it optionally would be one whose draw discipline depended on its caller
	 * @return the successor, or empty — which leaves the seat for the residue cascade in this same
	 *         pass (§4.4) and is what every shipped office answers
	 */
	public static Optional<FigureId> fill(Opening opening, Candidates candidates, Races races,
			Offices offices, RandomSource random) {
		Objects.requireNonNull(opening, "opening");
		Objects.requireNonNull(candidates, "candidates");
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(offices, "offices");
		Objects.requireNonNull(random, "random");

		Set<Identifier> source = opening.office().byPosition();

		// The whole of the shipped world takes this line. It is not an optimisation of the walk
		// below — that walk answers empty too — it is the statement that an office naming no source
		// has no pool to build rather than an empty one to search, which is the reading §6 records
		// for DF's 24 offices of 30.
		if (source.isEmpty()) {
			return Optional.empty();
		}

		List<FigureId> pool = pool(opening, candidates, races, offices, source);

		if (pool.isEmpty()) {
			return Optional.empty();
		}

		// §10.1, and it is the rule rather than a shortcut: a single candidate is taken without
		// touching the stream, so a world with exactly one candidate everywhere spends nothing and
		// §11's parity census can measure the arms against zero.
		return Optional.of(pool.size() == 1 ? pool.getFirst() : pool.get(random.nextInt(pool.size())));
	}

	/**
	 * Everybody sitting in one of the offices {@code source} names who passes the full gate list,
	 * in the order this entity's seats stand in — which is Pass B's order, so it is the same for
	 * two runs of the same world and the draw over it is reproducible.
	 *
	 * <p>Deduplicated by figure, because one person may hold two of the named offices and a pool
	 * listing them twice is a uniform draw that is not uniform over people.
	 */
	private static List<FigureId> pool(Opening opening, Candidates candidates, Races races,
			Offices offices, Set<Identifier> source) {
		List<FigureId> admitted = new ArrayList<>();
		Set<FigureId> seen = new LinkedHashSet<>();

		for (Seat seat : opening.seats()) {
			if (!source.contains(seat.office()) || !(seat instanceof Seat.Held held)
					|| !seen.add(held.holder())) {
				continue;
			}

			candidates.at(held.holder())
					.filter(candidate -> CandidateGates.refusal(candidate, opening, races, offices,
							source).isEmpty())
					.ifPresent(candidate -> admitted.add(candidate.id()));
		}

		return List.copyOf(admitted);
	}
}
