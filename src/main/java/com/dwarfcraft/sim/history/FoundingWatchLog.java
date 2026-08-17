package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;

import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * The console channel of a re-rolling founding (§S3.2.4): what T2.6's attempt loop used to write
 * inline, moved behind {@link FoundingWatch} so the loop stops having an opinion about where its
 * numbers go.
 *
 * <p>Nothing here is new. Every line said the same thing before this class existed; what changed is
 * that the log is now one sink among several rather than the only one there could be.
 */
public final class FoundingWatchLog implements FoundingWatch {
	private FoundingWatchLog() {
	}

	/** The log, as a watch. */
	public static FoundingWatch toLog() {
		return new FoundingWatchLog();
	}

	@Override
	public void begun(int attemptIndex) {
		// Silent on purpose. A world accepted first time is the overwhelmingly common case and it
		// would otherwise open every server log with a line about an attempt nobody will ever hear
		// about again. What is worth a line is a world being *discarded*, which is below.
	}

	@Override
	public void discarded(int attemptIndex, Set<RejectReason> reasons, long attemptNanos,
			long rejectedNanos) {
		// The measurement, at the only place that has it. A rejected attempt is a placement thrown
		// away and not a founding (T2.6c) — the years never ran — so what this line is for is
		// whether an unbounded re-roll is making progress, not whether it is affordable.
		DwarfCraft.LOGGER.warn("Attempt {} is discarded before its years and the world re-rolled: {}. "
				+ "That placement cost {}ms; {}ms has now been spent placing worlds nobody will see "
				+ "(§S3.2.4)",
				attemptIndex, describe(reasons), millis(attemptNanos), millis(rejectedNanos));
	}

	@Override
	public void accepted(int attemptIndex, Set<RejectReason> ignored, long acceptedNanos,
			long rejectedNanos) {
		if (attemptIndex > 0) {
			DwarfCraft.LOGGER.info("The world is founded on derived attempt {} of {}; the {} placements "
					+ "discarded before it cost {}ms", attemptIndex, attemptIndex + 1, attemptIndex,
					millis(rejectedNanos));
		}

		for (RejectReason reason : ignored) {
			// §S3.8: DF's Ignore branch is silent, and the silence is the one thing not copied. This
			// line changes no simulation outcome — the world is accepted either way — so it is
			// observability rather than a divergence, and a founding that quietly seats fewer
			// civilizations than the readout promised is the failure this project has recorded twice.
			DwarfCraft.LOGGER.warn("This world is kept short: {} ({}), and that reason's toggle says "
					+ "Ignore. History starts with fewer civilizations than the dial asked for "
					+ "(§S3.2.4)", reason, reason.description());
		}
	}

	static String describe(Set<RejectReason> reasons) {
		StringBuilder text = new StringBuilder();

		for (RejectReason reason : reasons) {
			text.append(text.isEmpty() ? "" : "; ").append(reason).append(" (")
					.append(reason.description()).append(')');
		}

		return text.toString();
	}

	static long millis(long nanos) {
		return TimeUnit.NANOSECONDS.toMillis(nanos);
	}
}
