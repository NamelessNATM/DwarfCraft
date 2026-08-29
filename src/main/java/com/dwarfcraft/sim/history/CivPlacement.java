package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.history.PlacementPool.Placement;

import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a placement is made of: the mint it calls, the report it ends with, and the one call a caller
 * with the thread to spare makes (§S3.2.3).
 *
 * <p><b>The placement itself is {@link PlacementPass}, and it is not a loop.</b> §15's D18 says a
 * founding pass has to be written as <em>place one civilization and return</em>, because the command
 * path spends a founding a slice per tick and a loop's only yield point is between two of its own
 * iterations. So the countdown, the stall detector, the quota's two mechanisms and the rule that ties
 * a decrement to a mint all live on the machine, and what is left here is the vocabulary that machine
 * is described in — plus {@link #place}, which is a driver over it and says so.
 *
 * <p>This is the other half of {@link PlacementPool}. The pool owns what can be drawn and the quota
 * that empties it; the pass owns the countdown and the ending; and §S3.3's mint — what a founding
 * civilization <em>gets</em>, and {@link CivFounder} is it — is behind the {@link Founder} below.
 *
 * <h2>What is not here</h2>
 *
 * <p>The machine was built and tested against a supplied founder before {@link CivFounder} existed,
 * because the countdown, the stall and the quota are decidable without knowing what a civilization is
 * made of, and because the mint failing is a case placement has to handle rather than one it can wait
 * for. Both properties held when the real founder arrived: nothing changed to accept it.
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
	 * <p><b>{@link #cause} is not derived, and it is the one thing in here that could not be.</b> A
	 * shortfall is visible from the counts; <em>why</em> is visible only from inside the loop, at the
	 * instant the stall is read, and the pool and the terrain that produced it are both gone by the
	 * time anybody asks (D11). So the loop states it and this carries it, once.
	 *
	 * @param placed the civilizations, in the order they were founded
	 * @param asked what the dial called for (§S3.2.1)
	 * @param refills how many cycles were dealt, the barren last one included
	 * @param unseated how many drawn pairs the founder could not seat, over the whole founding. A
	 *        count for the report rather than for the verdict — a founding that seated its dial can
	 *        still have failed a mint on the way, so this is not the shortfall and is not the cause
	 * @param cause why the founding stopped short, and {@link ShortfallCause#SEATED_IN_FULL} exactly
	 *        when it did not
	 */
	public record Report(List<Civilization> placed, int asked, int refills, int unseated,
			ShortfallCause cause) {
		public Report {
			placed = List.copyOf(placed);
			Objects.requireNonNull(cause, "cause");

			if ((cause == ShortfallCause.SEATED_IN_FULL) != (asked == placed.size())) {
				throw new IllegalArgumentException("a founding of " + placed.size() + " out of "
						+ asked + " reported " + cause + "; a founding is short exactly when it has a "
						+ "reason to be (D11)");
			}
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
					+ (stalled() ? ", " + shortfall() + " short — " + cause.description() : "");
		}
	}

	/**
	 * Founds {@code asked} civilizations out of {@code pool}, or as many of them as it can seat, and
	 * does not come back until it has.
	 *
	 * <p><b>A driver, not the placement.</b> {@link PlacementPass} is the placement, and this is the
	 * loop a caller that owns its thread for the duration is allowed to write over it: the startup
	 * founding behind a loading screen, and every test. A caller that has to give the thread back —
	 * {@code PreGeneration}, against a watchdog — drives {@link PlacementPass#step()} itself and
	 * stops whenever its slice is spent, which is the whole reason placement is a machine rather than
	 * this method's body (§15).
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
		return PlacementPass.over(asked, pool, random, founder).run();
	}
}
