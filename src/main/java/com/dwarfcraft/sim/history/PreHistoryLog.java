package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Founding progress as console lines (§A10).
 *
 * <p><b>The channel that always exists.</b> A loading screen is there only in singleplayer and a
 * progress bar is there only while the client is waiting; the log is read by an operator watching a
 * dedicated server start, by a player whose world seems stuck, and by whoever is debugging it later
 * from {@code logs/latest.log}. It is also the one that survives the thing going wrong: a founding
 * pass that throws in year 431 leaves a line saying it reached 430.
 *
 * <p><b>Throttled by time, not by count.</b> A line per year is five hundred lines for a fast world
 * and a wall of noise; a line per fixed percentage is silence for minutes on a slow one. An interval
 * gives the same reading rate whatever the world costs, which is the property that matters, because
 * the reader is deciding "is this moving" rather than "how far has it got".
 *
 * <p>The first and last lines are never throttled. "It started" and "it finished" are the two facts
 * a reader needs even when everything in between was too fast to report.
 */
public final class PreHistoryLog implements PreHistoryProgress {
	/** How often the pass says where it is. Slow enough to be quiet, often enough to read as alive. */
	public static final long DEFAULT_INTERVAL_MILLIS = 2_000L;

	private static final long NANOS_PER_MILLI = 1_000_000L;

	private final LongSupplier clockNanos;
	private final Consumer<String> sink;
	private final long intervalNanos;

	private long startedNanos;
	private long nextReportNanos;

	/**
	 * Package-private seam: a test supplies its own clock and collects the lines, because throttling
	 * is a property of when things are said and cannot be observed from a real clock.
	 */
	PreHistoryLog(LongSupplier clockNanos, Consumer<String> sink, long intervalMillis) {
		this.clockNanos = Objects.requireNonNull(clockNanos, "clockNanos");
		this.sink = Objects.requireNonNull(sink, "sink");
		this.intervalNanos = intervalMillis * NANOS_PER_MILLI;
	}

	/** Progress on the mod's logger, at the shipped interval. */
	public static PreHistoryLog toLog() {
		return new PreHistoryLog(System::nanoTime, DwarfCraft.LOGGER::info, DEFAULT_INTERVAL_MILLIS);
	}

	@Override
	public void begin(int totalYears) {
		startedNanos = clockNanos.getAsLong();
		nextReportNanos = startedNanos + intervalNanos;

		if (totalYears > 0) {
			sink.accept("Founding the world: " + totalYears
					+ " years of history to run, over the world and every civilized region");
		}
	}

	@Override
	public void year(int yearsDone, int totalYears) {
		long now = clockNanos.getAsLong();

		if (now < nextReportNanos || yearsDone >= totalYears) {
			// The last year is not reported here: end() says it, and saying both would put two
			// lines about the same moment in the log with different wording.
			return;
		}

		nextReportNanos = now + intervalNanos;
		long elapsed = now - startedNanos;

		sink.accept("Founding the world: " + yearsDone + " of " + totalYears + " years ("
				+ percent(yearsDone, totalYears) + "%), " + seconds(elapsed) + "s elapsed, about "
				+ seconds(remaining(elapsed, yearsDone, totalYears)) + "s to go");
	}

	@Override
	public void end(int totalYears, long elapsedNanos) {
		if (totalYears == 0) {
			// §A9: an honest answer, and one worth a line — a world that founded instantly and a
			// world that never founded look identical in a log that only reports work.
			sink.accept("Founded the world with no pre-history");
			return;
		}

		sink.accept("Founded the world: " + totalYears + " years in " + seconds(elapsedNanos) + "s");
	}

	/**
	 * How long the rest is expected to take, from how long this much took. Linear on purpose: the
	 * cost of a year does not trend over a pass, and an estimate nobody can explain is worse than a
	 * crude one — it is read as a promise rather than as a rate.
	 */
	private static long remaining(long elapsedNanos, int yearsDone, int totalYears) {
		if (yearsDone <= 0) {
			return 0L;
		}

		return elapsedNanos / yearsDone * (totalYears - yearsDone);
	}

	private static long percent(int done, int total) {
		return total == 0 ? 100L : Math.round(done * 100.0 / total);
	}

	private static String seconds(long nanos) {
		return String.format("%.1f", nanos / 1_000_000_000.0);
	}
}
