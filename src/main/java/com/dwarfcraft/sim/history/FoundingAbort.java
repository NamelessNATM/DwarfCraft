package com.dwarfcraft.sim.history;

import java.util.Objects;

/**
 * Whether the player has stopped waiting (§S3.2.4).
 *
 * <h2>This is the bound, and it is DF's rather than an invented one</h2>
 *
 * <p>T2.6 left the re-rollable reason unbounded and was right to: a guessed attempt cap is exactly
 * what §S3.2.3 refused for the stall detector, and no caller yet knows whether another attempt
 * helps. But "unbounded" was only ever half of what DF does. DF's re-roll has no cap either — what
 * it has is a player who can see the reject count climbing and a key that stops it. The bound is the
 * person, not a number, and copying the mechanic means copying that half too rather than inventing
 * the number DF does not have.
 *
 * <p><b>Polled between attempts, and at a year boundary inside one.</b> Both are points at which the
 * founding is between two whole units of work: an attempt is a whole world and half of one is not a
 * world, and a year is the unit the player chose and the unit the progress bar moves in. Nothing
 * finer is offered, because a founding stopped in the middle of a stage would leave the half-written
 * state that §A8.1's per-year commit exists to prevent.
 *
 * <p>Answering {@code true} does not stop anything by itself. What stops is the loop that asks, by
 * throwing {@link FoundingAborted}; this interface only ever reports a decision somebody else made.
 */
@FunctionalInterface
public interface FoundingAbort {
	/**
	 * Whether the founding should be abandoned.
	 *
	 * <p>Called from the thread running the founding and answered from wherever the player is — so an
	 * implementation that reads a field must make that field safe to read across threads. Called
	 * often enough that it must be cheap, and never so often that a stage is interrupted.
	 */
	boolean requested();

	/** Nobody is watching, so nothing is ever put down. What a test and a dedicated server run with. */
	static FoundingAbort never() {
		return () -> false;
	}

	/**
	 * The year boundary as an abort check: a {@link PreHistoryProgress} that throws
	 * {@link FoundingAborted} the first time a year finishes with {@code abort} requested.
	 *
	 * <p><b>Why the abort rides the progress channel rather than a parameter of its own.</b> Every
	 * year of every tier already reports itself through {@link PreHistoryProgress} — the world's years
	 * and each civilized region's, through the one sink {@code WorldFounding} composes — so the
	 * progress calls are already exactly the set of points at which the founding is between two whole
	 * years. Threading a second parameter through {@code PreHistory} and {@code RegionFounding} would
	 * add an argument to both to reach the same call sites, and would let the two lists drift.
	 *
	 * <p>The check is on {@code year} and not on {@code begin} or {@code end}: a founding is abandoned
	 * while it runs, and a world already finished is not worth refusing.
	 *
	 * @param attemptIndex which attempt this founding is, for the exception to name
	 */
	static PreHistoryProgress checkedEachYear(FoundingAbort abort, int attemptIndex) {
		Objects.requireNonNull(abort, "abort");

		return new PreHistoryProgress() {
			@Override
			public void begin(int totalYears) {
			}

			@Override
			public void year(int yearsDone, int totalYears) {
				if (abort.requested()) {
					throw new FoundingAborted(attemptIndex);
				}
			}

			@Override
			public void end(int totalYears, long elapsedNanos) {
			}
		};
	}
}
