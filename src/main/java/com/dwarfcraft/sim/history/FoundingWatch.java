package com.dwarfcraft.sim.history;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What a re-rolling founding says about itself while it runs (§S3.2.4).
 *
 * <p><b>T2.6 measured every attempt and told nobody but the log.</b> The cost of a discarded world
 * was computed at the only place that has it and then written where a player watching a world being
 * created cannot see it — which makes an unbounded re-roll indistinguishable from a hang, because
 * the one thing that would tell them apart is the attempt counter climbing. DF's player watches that
 * counter and decides when to stop. This is the channel that lets ours do the same.
 *
 * <p><b>Reporting is a parameter, not a dependency</b>, exactly as {@link PreHistoryProgress} is for
 * the years. {@link FoundingAttempts} takes one of these and calls it; it does not know what a log
 * is, what a loading screen is, or that either exists. That is what lets the attempt loop be tested
 * for what it announces without a client, and what lets the same loop drive a console line, a screen
 * a player can read, or nothing at all.
 */
public interface FoundingWatch {
	/** Attempt {@code attemptIndex} is starting. Called once per attempt, before any of it runs. */
	void begun(int attemptIndex);

	/**
	 * Attempt {@code attemptIndex} was thrown away.
	 *
	 * @param reasons why the policy rejected it — the reasons, not the world, because a discarded
	 *        world is not a thing anybody may look at afterwards
	 * @param attemptNanos what this attempt cost, which is a placement and not a founding (T2.6c):
	 *        the verdict is reached before the years, so a discarded attempt never ran any
	 * @param rejectedNanos what the discarded attempts have cost between them, this one included
	 */
	void discarded(int attemptIndex, Set<RejectReason> reasons, long attemptNanos,
			long rejectedNanos);

	/**
	 * Attempt {@code attemptIndex} was kept, and the founding is over.
	 *
	 * @param ignored reasons the kept world raised that the policy chose to live with
	 * @param acceptedNanos what the kept attempt cost, its placement and its years together
	 */
	void accepted(int attemptIndex, Set<RejectReason> ignored, long acceptedNanos,
			long rejectedNanos);

	/** Reports nothing. What a test, or a founding nobody is waiting on, runs with. */
	static FoundingWatch none() {
		return new FoundingWatch() {
			@Override
			public void begun(int attemptIndex) {
			}

			@Override
			public void discarded(int attemptIndex, Set<RejectReason> reasons, long attemptNanos,
					long rejectedNanos) {
			}

			@Override
			public void accepted(int attemptIndex, Set<RejectReason> ignored, long acceptedNanos,
					long rejectedNanos) {
			}
		};
	}

	/**
	 * Reports to all of {@code sinks}, in order.
	 *
	 * <p>The same two audiences the years have (§A10) and the same reason for composing rather than
	 * choosing: an operator reading a console cannot see a loading screen, and the player watching one
	 * will never read the log.
	 */
	static FoundingWatch of(FoundingWatch... sinks) {
		List<FoundingWatch> all = List.of(sinks);

		for (FoundingWatch sink : all) {
			Objects.requireNonNull(sink, "sink");
		}

		return new FoundingWatch() {
			@Override
			public void begun(int attemptIndex) {
				for (FoundingWatch sink : all) {
					sink.begun(attemptIndex);
				}
			}

			@Override
			public void discarded(int attemptIndex, Set<RejectReason> reasons, long attemptNanos,
					long rejectedNanos) {
				for (FoundingWatch sink : all) {
					sink.discarded(attemptIndex, reasons, attemptNanos, rejectedNanos);
				}
			}

			@Override
			public void accepted(int attemptIndex, Set<RejectReason> ignored, long acceptedNanos,
					long rejectedNanos) {
				for (FoundingWatch sink : all) {
					sink.accepted(attemptIndex, ignored, acceptedNanos, rejectedNanos);
				}
			}
		};
	}
}
