package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.worklist.WorkListScope;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * §A10: a founding pass that takes minutes has to say so while it takes them.
 *
 * <p><b>Done criterion.</b> Five hundred years report progress rather than running silently, and
 * what they report is throttled to a reading rate rather than to a year count — so a world that
 * costs minutes produces a line every couple of seconds and a world that costs milliseconds does
 * not produce five hundred of them.
 */
class PreHistoryProgressTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final int LONG_WORLD = 500;
	private static final long INTERVAL_MILLIS = 2_000L;
	private static final long NANOS_PER_MILLI = 1_000_000L;

	/** The pass reports every year it runs, in order, with the total it was asked for. */
	@Test
	void everyYearIsReportedInOrder() {
		Recorder recorder = new Recorder();

		run(new WorldAge(LONG_WORLD), recorder);

		assertEquals(List.of(LONG_WORLD), recorder.begun);
		assertEquals(LONG_WORLD, recorder.years.size(), "a year ran without being reported");

		for (int index = 0; index < recorder.years.size(); index++) {
			assertEquals(index + 1, recorder.years.get(index),
				"progress skipped, repeated or reordered a year");
		}

		assertEquals(1, recorder.ended.size());
		assertEquals(LONG_WORLD, recorder.ended.getFirst());
	}

	/**
	 * A world with no pre-history still opens and closes. "Founded instantly" and "never founded"
	 * are different facts, and a reporter that only speaks when there is work cannot tell them apart
	 * (§A9).
	 */
	@Test
	void aWorldWithNoPreHistoryStillReportsThatItIsFounded() {
		Recorder recorder = new Recorder();

		run(WorldAge.NONE, recorder);

		assertEquals(List.of(0), recorder.begun);
		assertEquals(List.of(), recorder.years);
		assertEquals(List.of(0), recorder.ended);
	}

	/**
	 * <b>The done criterion, as a reader would check it.</b> A five-hundred-year founding that takes
	 * a quarter of an hour says something roughly every two seconds — not once, not five hundred
	 * times — and every line names the year, the total and a percentage.
	 */
	@Test
	void aSlowFoundingReportsAtAReadingRateRatherThanPerYear() {
		AtomicLong clock = new AtomicLong();
		List<String> lines = new ArrayList<>();

		// Two seconds a year: a world that costs sixteen minutes, which is the shape §A10 is about.
		PreHistoryLog log = new PreHistoryLog(clock::get, lines::add, INTERVAL_MILLIS);
		int years = 30;

		log.begin(years);

		for (int year = 1; year <= years; year++) {
			clock.addAndGet(2_000L * NANOS_PER_MILLI);
			log.year(year, years);
		}

		log.end(years, clock.get());

		assertTrue(lines.size() > 2, "a sixteen-minute founding said nothing while it ran");
		assertTrue(lines.size() <= years + 1,
			"a line per year or more; the throttle is not throttling");

		assertTrue(lines.getFirst().contains("30 years"), lines.getFirst());
		assertTrue(lines.getLast().startsWith("Founded the world: 30 years in"), lines.getLast());

		for (String line : lines.subList(1, lines.size() - 1)) {
			assertTrue(line.contains(" of " + years), line + " does not say what it is out of");
			assertTrue(line.contains("%"), line + " has no percentage in it");
			assertTrue(line.contains("to go"), line + " does not say how much is left");
		}
	}

	/** And a founding too fast to need reporting does not produce a wall of it. */
	@Test
	void aFastFoundingReportsOnlyThatItStartedAndFinished() {
		AtomicLong frozen = new AtomicLong();
		List<String> lines = new ArrayList<>();

		PreHistoryLog log = new PreHistoryLog(frozen::get, lines::add, INTERVAL_MILLIS);

		log.begin(LONG_WORLD);

		for (int year = 1; year <= LONG_WORLD; year++) {
			log.year(year, LONG_WORLD);
		}

		log.end(LONG_WORLD, 0L);

		assertEquals(2, lines.size(), "an instant founding logged a line per year: " + lines);
	}

	/** The last year is reported once, by the line that says it finished — not twice. */
	@Test
	void theFinalYearDoesNotProduceTwoLines() {
		AtomicLong clock = new AtomicLong();
		List<String> lines = new ArrayList<>();

		PreHistoryLog log = new PreHistoryLog(clock::get, lines::add, INTERVAL_MILLIS);

		log.begin(2);
		clock.addAndGet(10_000L * NANOS_PER_MILLI);
		log.year(1, 2);
		clock.addAndGet(10_000L * NANOS_PER_MILLI);
		log.year(2, 2);
		log.end(2, clock.get());

		assertEquals(3, lines.size(), lines.toString());
		assertTrue(lines.get(1).contains("1 of 2 years"), lines.get(1));
		assertTrue(lines.get(2).startsWith("Founded the world:"), lines.get(2));
	}

	/** A world with no pre-history says so rather than reporting a founding that ran no years. */
	@Test
	void theEmptyWorldGetsItsOwnLine() {
		List<String> lines = new ArrayList<>();
		PreHistoryLog log = new PreHistoryLog(new AtomicLong()::get, lines::add, INTERVAL_MILLIS);

		log.begin(0);
		log.end(0, 0L);

		assertEquals(List.of("Founded the world with no pre-history"), lines);
	}

	/** Both audiences hear the same pass: composing does not drop or reorder anything. */
	@Test
	void composedSinksAllHearEveryCallback() {
		Recorder console = new Recorder();
		Recorder screen = new Recorder();

		run(new WorldAge(3), PreHistoryProgress.of(console, screen));

		assertEquals(List.of(3), console.begun);
		assertEquals(console.begun, screen.begun);
		assertEquals(List.of(1, 2, 3), console.years);
		assertEquals(console.years, screen.years);
		assertEquals(console.ended, screen.ended);
	}

	/** Reporting nothing is a valid choice and must not be a special case in the loop. */
	@Test
	void aSilentFoundingRunsTheSameYears() {
		PreHistory.Report silent = run(new WorldAge(20), PreHistoryProgress.none());
		Recorder recorder = new Recorder();
		PreHistory.Report reported = run(new WorldAge(20), recorder);

		assertEquals(silent.passes().size(), reported.passes().size());
		assertFalse(silent.isEmpty());
	}

	private static PreHistory.Report run(WorldAge age, PreHistoryProgress progress) {
		WorkListScope scope = PreHistory.worldScope(Chronicle.none(), ActorRoster.EMPTY);

		try (RandomScope worldStream = RandomScope.root(SEED, scope.name())) {
			return PreHistory.run(AnnualCycle.machine(), scope, age, worldStream, progress);
		}
	}

	/** Every callback, in the order it arrived. */
	private static final class Recorder implements PreHistoryProgress {
		private final List<Integer> begun = new ArrayList<>();
		private final List<Integer> years = new ArrayList<>();
		private final List<Integer> ended = new ArrayList<>();

		@Override
		public void begin(int totalYears) {
			begun.add(totalYears);
		}

		@Override
		public void year(int yearsDone, int totalYears) {
			assertEquals(begun.getFirst(), totalYears, "the total changed mid-pass");
			years.add(yearsDone);
		}

		@Override
		public void end(int totalYears, long elapsedNanos) {
			ended.add(totalYears);
		}
	}
}
