package com.dwarfcraft.sim.history;

import java.util.List;
import java.util.Objects;

/**
 * What a founding pass says about itself while it runs (§A10).
 *
 * <p><b>A world with five centuries behind it takes minutes to found, and that is correct.</b> The
 * player asked for an old world; the cost of an old world is the years in it. What is not acceptable
 * is paying that cost behind a screen that looks like a crash — the difference between a long
 * operation and a hung one is entirely whether it says anything, and a founding pass that says
 * nothing is indistinguishable from a deadlock in the one phase of the game where nobody can open a
 * console and look.
 *
 * <p><b>Reporting is a parameter, not a dependency.</b> {@link PreHistory} takes one of these and
 * calls it; it does not know what a log is, what a loading screen is, or that either exists. That is
 * what lets the founding loop be tested for the progress it emits without a server, and what lets
 * the same loop drive a console line, a vanilla progress bar, or nothing at all.
 */
public interface PreHistoryProgress {
	/** The pass is about to run {@code totalYears} years. Called once, before the first year. */
	void begin(int totalYears);

	/**
	 * {@code yearsDone} of {@code totalYears} have finished. Called once per year, on the thread
	 * running the pass, so an implementation that does real work here pays for it every year.
	 */
	void year(int yearsDone, int totalYears);

	/** The pass is over. Called once, even for a world with no pre-history at all. */
	void end(int totalYears, long elapsedNanos);

	/** Reports nothing. What a test, or a founding that nobody is waiting on, runs with. */
	static PreHistoryProgress none() {
		return new PreHistoryProgress() {
			@Override
			public void begin(int totalYears) {
			}

			@Override
			public void year(int yearsDone, int totalYears) {
			}

			@Override
			public void end(int totalYears, long elapsedNanos) {
			}
		};
	}

	/**
	 * Reports to all of {@code sinks}, in order.
	 *
	 * <p>The founding of a world has two audiences that cannot see each other's channel: an operator
	 * reading a console, and a player watching a loading screen. Composing rather than choosing is
	 * what keeps the pass from having to know which one it has.
	 */
	static PreHistoryProgress of(PreHistoryProgress... sinks) {
		List<PreHistoryProgress> all = List.of(sinks);

		for (PreHistoryProgress sink : all) {
			Objects.requireNonNull(sink, "sink");
		}

		return new PreHistoryProgress() {
			@Override
			public void begin(int totalYears) {
				for (PreHistoryProgress sink : all) {
					sink.begin(totalYears);
				}
			}

			@Override
			public void year(int yearsDone, int totalYears) {
				for (PreHistoryProgress sink : all) {
					sink.year(yearsDone, totalYears);
				}
			}

			@Override
			public void end(int totalYears, long elapsedNanos) {
				for (PreHistoryProgress sink : all) {
					sink.end(totalYears, elapsedNanos);
				}
			}
		};
	}
}
