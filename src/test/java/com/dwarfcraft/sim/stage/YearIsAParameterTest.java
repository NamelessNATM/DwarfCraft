package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.time.SimCalendar;
import com.dwarfcraft.sim.worklist.WorkListScope;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * §A2, and the most important test in this set.
 *
 * <p>DF reads {@code cur_year} from one global inside every stage. It can: there is one world,
 * fully resident, and every entity is at the same year by construction. We have many clocks — a
 * region catching up from year 40 runs its stages at 40 while global history is at 300 — so a stage
 * that read a world clock would silently see 300 and date everything it wrote two and a half
 * centuries wrong. Silently is the problem: the records look fine, the world is incoherent, and
 * nothing fails until somebody reads a tombstone that predates its own birth.
 *
 * <p>So the year is passed down and used, and the scan below is the enforcement. It is crude on
 * purpose and cannot be satisfied by an indirection: the day something in the stage package imports
 * the calendar, or reaches a server or a level it could ask, this fails on that commit.
 */
class YearIsAParameterTest {
	private static final Path STAGES = Path.of("src/main/java/com/dwarfcraft/sim/stage");

	/**
	 * <b>The done criterion.</b> No class in the stage package references the calendar at all.
	 *
	 * <p>The test itself names {@link SimCalendar} to prove the type is on the classpath and the
	 * scan would see it — a guard that passes because it is looking for something that does not
	 * exist is worse than no guard.
	 */
	@Test
	void noStageClassReadsTheCalendar() {
		assertEquals(SimCalendar.class.getSimpleName(), "SimCalendar",
			"this guard scans for a name that must be the calendar's");

		assertEquals(Set.of(), filesMatching(Pattern.compile("SimCalendar")),
			"a stage package class reads the world calendar; the year is a parameter (§A2), and a "
					+ "region at year 40 reading a global would silently see 300");
	}

	/**
	 * And nothing there can reach a clock the long way round. A stage holding a server or a level
	 * could ask the world what year it is, which is the same defect with one more hop in it — and
	 * §S4.5 rules those out of a worker thread anyway.
	 */
	@Test
	void noStageClassReachesAServerOrALevel() {
		assertEquals(Set.of(),
			filesMatching(Pattern.compile("\\b(MinecraftServer|ServerLevel|LevelAccessor)\\b")),
			"a stage package class reaches the world; a stage sees its scope, its lists and its "
					+ "year (§A2, §S4.5)");
	}

	/**
	 * Nor may a stage keep its own idea of what year it is between passes.
	 *
	 * <p>A stage instance is built once and run for every year of every scope, so a year in a field
	 * there is a year that outlives the pass it came from — the second region to use the machine
	 * would inherit the first one's clock. A year in a local variable is the opposite and is how a
	 * stage is supposed to work: it came from {@link StageContext} this pass and dies with it.
	 */
	@Test
	void noStageKeepsAYearOfItsOwn() {
		for (Stage stage : AnnualCycle.machine().stages()) {
			for (Field field : stage.getClass().getDeclaredFields()) {
				boolean numeric = field.getType() == int.class || field.getType() == long.class;

				assertFalse(numeric && field.getName().toLowerCase(Locale.ROOT).contains("year"),
					() -> stage.name() + " holds a year in field '" + field.getName()
							+ "'; the year arrives as a parameter every pass (§A2)");
			}
		}
	}

	/**
	 * The behavioural half. A region three centuries behind runs the years it owes, in order, and
	 * every stage of every pass is told the year of that pass — not the year anything else is in.
	 */
	@Test
	void aRegionBehindTheWorldRunsTheYearsItOwes() {
		List<Integer> seen = new ArrayList<>();
		Stage watcher = new RecordingStage("watch", StagePhase.STEP, seen::add);

		StageMachine machine = StageMachine.of(watcher, new AdvanceYearStage());
		WorkListScope region = WorkListScope.of("region:3,-2", List.of(), List.of(),
				ActorRoster.EMPTY);

		try (RandomScope scope = RandomScope.root(1L, "region:3,-2")) {
			for (int year = 38; year <= 42; year++) {
				try (RandomScope yearStream = scope.push("year:" + year)) {
					assertEquals(year, machine.runYear(region, year, yearStream).year());
				}
			}
		}

		assertEquals(List.of(38, 39, 40, 41, 42), seen);
	}

	/** Every stage of one pass is handed the same year (§A4.2), including the one that closes it. */
	@Test
	void everyStageInOnePassStampsTheSameYear() {
		List<Integer> build = new ArrayList<>();
		List<Integer> step = new ArrayList<>();
		List<Integer> close = new ArrayList<>();

		StageMachine machine = StageMachine.of(
				new RecordingStage("build", StagePhase.BUILD, build::add),
				new RecordingStage("step", StagePhase.STEP, step::add),
				new RecordingStage("close", StagePhase.CLOSE, close::add),
				new AdvanceYearStage());

		runOnce(machine, 1102);

		assertEquals(List.of(1102), build);
		assertEquals(build, step);
		assertEquals(build, close);
	}

	private static void runOnce(StageMachine machine, int year) {
		WorkListScope scope = WorkListScope.of("global", List.of(), List.of(),
				ActorRoster.EMPTY);

		try (RandomScope root = RandomScope.root(7L, "world");
				RandomScope yearStream = root.push("year:" + year)) {
			machine.runYear(scope, year, yearStream);
		}
	}

	private static Set<String> filesMatching(Pattern pattern) {
		Set<String> matched = new TreeSet<>();

		for (Path source : sources()) {
			if (pattern.matcher(read(source)).find()) {
				matched.add(source.getFileName().toString());
			}
		}

		return matched;
	}

	private static List<Path> sources() {
		try (Stream<Path> files = Files.walk(STAGES)) {
			List<Path> java = files.filter(path -> path.toString().endsWith(".java")).toList();
			assertTrue(java.size() >= 10, "the scan found no stage package to scan: " + STAGES);
			return java;
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk " + STAGES.toAbsolutePath(), failure);
		}
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	/** A stage that reports the year it was told, and does nothing else. */
	private record RecordingStage(String name, StagePhase phase, IntConsumer sink)
			implements Stage {
		@Override
		public void run(StageContext context) {
			sink.accept(context.year());
		}
	}
}
