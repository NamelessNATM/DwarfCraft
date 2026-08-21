package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.history.PlacementPool.Placement;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The placement loop: the dial's countdown, spent one completed civilization at a time, over a pool
 * that refills until a whole cycle of it places nothing (§S3.2.3).
 *
 * <p>This is the other half of {@link PlacementPool}. The pool owns what can be drawn and the quota
 * that empties it; this owns the countdown, the stall detector, and the rule that ties a decrement to
 * a mint. §S3.2.3's pseudocode is transcribed below with one step added, and the added step is called
 * out where it happens.
 *
 * <h2>The decrement is in the same block as the mint</h2>
 *
 * <p>A slot is spent on a <em>completed</em> civilization and on nothing else. Every upstream failure
 * — a pair whose template spent its quota mid-cycle, a founder that could find no site — loops back
 * with the countdown, the quota and the ordinal all untouched, having consumed only the pair it drew.
 *
 * <p><b>No partial or aborted civilization is representable</b>, and that is a property of the
 * {@link Founder} signature rather than of any check in here: it hands back a finished
 * {@link Civilization} or it hands back nothing. There is no half-built record for this loop to
 * discard, so there is no path on which one is written, logged, counted, or seen.
 *
 * <h2>The stall detector is the termination rule, and it is not an attempt limit</h2>
 *
 * <p>The countdown is snapshotted at each refill and compared at the next: one complete cycle that
 * placed nothing ends the founding. That is DF's, copied exactly, and the reason to copy it rather
 * than bound the attempts is that it scales with the world instead of with a guessed number — a world
 * of three pairs and a world of thirty both give up after exactly one barren cycle, and neither can
 * spin.
 *
 * <p>The snapshot opens at {@code -1} rather than at the count, because no cycle has been dealt when
 * the first refill happens and a count of zero would otherwise read as a stall before anything was
 * tried. Every other legal state is caught by it: a pool with no candidates at all — no people
 * declares a template, or the pack shipped none — refills empty, and the second pass over that
 * emptiness is a stall like any other rather than a case anybody wrote a branch for (§S3.2.4's second
 * failure reason).
 *
 * <p><b>Giving up is reported, not decided.</b> A short founding is §S3.2.4's Reject/Ignore toggle to
 * resolve; this returns a {@link Report} carrying the shortfall and logs it, because the one thing
 * §S3.2.4 forbids is a founding that quietly seats fewer civilizations than the readout promised.
 *
 * <h2>The randomness is the refill's, and this loop adds none</h2>
 *
 * <p>A cycle is shuffled once at {@link PlacementPool#refill}, so a draw is a take from the front and
 * consumes nothing. The only call in here that touches the world's stream is the refill, and the
 * {@link Founder} is handed no source at all — whatever it draws for is scoped by its own caller
 * (§A1), and the order civilizations are placed in stays a property of the cycle's one shuffle.
 *
 * <h2>Two mechanisms bound the quota, and they are not one rule</h2>
 *
 * <p>DF erases <em>one pair at a time</em>: the draw tests the front pair, and a pair whose template
 * is over quota is deleted and the new front tested, so the several pairs of an over-quota template
 * come out across successive iterations and the template-level effect is emergent from pairwise
 * deletion. T2.4 reaches the same end state from the other side — a refill rebuilds the pool
 * <em>without</em> the spent templates, so those pairs are never dealt in the first place.
 *
 * <p><b>Both are here, and the second does not subsume the first.</b> Refill-time exclusion cannot
 * reach a cycle already dealt: a template that spends its quota halfway through a cycle still has its
 * remaining pairs sitting in the pool, and drawing one is exactly the over-quota placement
 * {@link PlacementPool#placed} refuses. So the draw below discards a pair whose template is spent —
 * DF's erase-and-retest, written as a discard and a re-entry — and the refill exclusion keeps that
 * from being the common path. One end state, two mechanisms, and the reason it is worth writing down
 * is that a reader who assumed the exclusion was the whole rule would read the discard as dead code
 * and delete it.
 *
 * <h2>What is not here</h2>
 *
 * <p>What a founding civilization <em>gets</em> — values, a name, a site, territory, a ruler (§S3.3)
 * — is the {@link Founder}'s, and {@link CivFounder} is it (T3.1). The loop was built and tested
 * against a supplied one before that founder existed, because the countdown, the stall and the quota
 * are decidable without knowing what a civilization is made of, and because the mint failing is a
 * case this loop has to handle rather than one it can wait for. Both properties held when the real
 * founder arrived: nothing here changed to accept it.
 */
public final class CivPlacement {
	private CivPlacement() {
	}

	/**
	 * Mints one civilization from a drawn pair, or reports that it could not (§S3.3).
	 *
	 * <p>Returning {@link Optional#empty()} is the "place a civ" step failing, and it costs the pair
	 * that was drawn and nothing else. It is not an error channel: a founder that has hit something
	 * wrong should throw, because a founding that silently degrades is what §S3.2.4 exists to prevent.
	 *
	 * <p><b>The shipped founder no longer takes this arm</b> (F1.2). It used to be "no site the pair
	 * could be seated at", which the exclusive seat pool made reachable; crowding is a penalty rather
	 * than an exclusion now, so {@link CivFounder} always finds somewhere. The absence stays in the
	 * signature because a mint that cannot fail is a property of today's steps rather than of this
	 * interface — the tile selector and the reclaim filter both fail per candidate — and because a
	 * loop that could not express a failed mint would have to be reopened to accept one.
	 *
	 * @param ordinal how many civilizations this founding has completed, which is this one's index if
	 *        it completes. Dense and gap-free by construction — a failed mint does not advance it, so
	 *        the {@code n}-th civilization of a world is always {@code CivId.of(seed, n)}.
	 */
	@FunctionalInterface
	public interface Founder {
		Optional<Civilization> found(Placement placement, int ordinal);
	}

	/**
	 * What a founding placed, and what it fell short by.
	 *
	 * <p>{@link #stalled} is derived rather than stored: a founding ends when the countdown reaches
	 * zero or when a cycle places nothing, so a shortfall <em>is</em> a stall and a second field
	 * recording it would be a second answer able to disagree with the first (§S3.6.4).
	 *
	 * @param placed the civilizations, in the order they were founded
	 * @param asked what the dial called for (§S3.2.1)
	 * @param refills how many cycles were dealt, the barren last one included
	 */
	public record Report(List<Civilization> placed, int asked, int refills) {
		public Report {
			placed = List.copyOf(placed);
		}

		/** How many of the dial's civilizations the world could not seat. */
		public int shortfall() {
			return asked - placed.size();
		}

		/** Whether a cycle placed nothing and the founding gave up short (§S3.2.4). */
		public boolean stalled() {
			return shortfall() > 0;
		}

		@Override
		public String toString() {
			return "placed " + placed.size() + " of " + asked + " civilizations over " + refills
					+ (refills == 1 ? " cycle" : " cycles")
					+ (stalled() ? ", " + shortfall() + " short" : "");
		}
	}

	/**
	 * Founds {@code asked} civilizations out of {@code pool}, or as many of them as it can seat.
	 *
	 * <p>{@code pool} is drawn down and refilled in place, and comes back holding whatever the last
	 * cycle left; it is the caller's, and its tally is what a later founding of the same world would
	 * have to continue from.
	 *
	 * @param asked the dial (§S3.2.1). Zero founds nothing, touches neither the pool nor the stream,
	 *        and is not a stall — a world the player asked to have no civilizations is a world that
	 *        succeeded at having none.
	 * @param random the world's stream, drawn from once per refill and nowhere else
	 */
	public static Report place(int asked, PlacementPool pool, RandomSource random, Founder founder) {
		Objects.requireNonNull(pool, "pool");
		Objects.requireNonNull(random, "random");
		Objects.requireNonNull(founder, "founder");

		if (asked < 0) {
			throw new IllegalArgumentException("a founding of " + asked + " civilizations; the dial's "
					+ "bottom is zero and that is a count of none, not a debt (§S3.2.1)");
		}

		List<Civilization> placed = new ArrayList<>();
		int left = asked;
		int refills = 0;

		// -1 rather than `asked`: no cycle has been dealt when the first refill comes round, so
		// nothing can yet have failed to place anything.
		int snapshot = -1;

		while (left > 0) {
			if (pool.isEmpty()) {
				if (left == snapshot) {
					// A whole cycle placed nothing. Operationally, that is "the terrain cannot
					// support it" — and it is the same observation whether every template is spent
					// or every mint failed, which is why there is one test and not two.
					break;
				}

				snapshot = left;
				pool.refill(random);
				refills++;
				continue;
			}

			Placement placement = pool.draw();

			// DF's erase-and-retest, and the step §S3.2.3's pseudocode does not have because its
			// pool is one entry per template. Reachable only within the cycle a template spends its
			// quota in; the next refill drops its pairs outright.
			if (pool.exhausted(placement.template())) {
				continue;
			}

			Optional<Civilization> founded = founder.found(placement, placed.size());

			if (founded.isEmpty()) {
				// Drawn, not placed: the pair is gone from this cycle and nothing else moved.
				continue;
			}

			// One block, and it is the whole decrement rule: the civilization exists, so the slot
			// and the quota are spent together and neither can be spent without it.
			placed.add(founded.get());
			pool.placed(placement);
			left--;
		}

		Report report = new Report(placed, asked, refills);

		if (report.stalled()) {
			// Falling short is §S3.2.4's toggle to act on; falling short silently is the defect this
			// project has recorded twice, so it is said out loud either way.
			DwarfCraft.LOGGER.warn("The world seats {} of the {} civilizations it asked for: a whole "
					+ "placement cycle founded nothing (§S3.2.4). Pool: {}", placed.size(), asked,
					pool);
		}

		return report;
	}
}
