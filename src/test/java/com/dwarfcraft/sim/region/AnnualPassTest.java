package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * §S7.1, §S7.3 and §S7.7: a region runs one pass per owed year, the years it owes and no others, and a
 * year's outcome depends on the region and the year rather than on when or in what company it ran.
 */
class AnnualPassTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	private static final RegionPos HOME = new RegionPos(0, 0);

	@Test
	void aPassRunsEveryOwedYearOnceInOrder() {
		Recorder recorder = new Recorder("census");

		assertEquals(150, run(AnnualPass.of(recorder), new CatchUpSpan(300, 450)));

		assertEquals(150, recorder.years.size());
		assertEquals(301, recorder.years.getFirst(), "the baseline year has already been simulated");
		assertEquals(450, recorder.years.getLast());

		for (int i = 0; i < recorder.years.size(); i++) {
			assertEquals(301 + i, recorder.years.get(i), "years must run in order, oldest first");
		}
	}

	@Test
	void aRegionThatOwesNothingRunsNothing() {
		Recorder recorder = new Recorder("census");

		assertEquals(0, run(AnnualPass.of(recorder), CatchUpSpan.none(300)));
		assertTrue(recorder.years.isEmpty());
	}

	@Test
	void aRegionNobodyHasSimulatedRunsItsWholeHistory() {
		Recorder recorder = new Recorder("census");

		run(AnnualPass.of(recorder), new CatchUpSpan(RegionState.FIRST_YEAR, 300));

		assertEquals(300, recorder.years.size());
		assertEquals(1, recorder.years.getFirst());
		assertEquals(300, recorder.years.getLast());
	}

	/**
	 * The §S6.4 payoff: an evicted region resuming from its baseline must produce, for the years it
	 * re-enters on, exactly what it would have produced had it never left.
	 */
	@Test
	void resumingFromABaselineAgreesWithARegionThatNeverLeft() {
		Recorder continuous = new Recorder("census");
		run(AnnualPass.of(continuous), new CatchUpSpan(RegionState.FIRST_YEAR, 450));

		Recorder resumed = new Recorder("census");
		run(AnnualPass.of(resumed), new CatchUpSpan(300, 450));

		assertEquals(continuous.draws.subList(300, 450), resumed.draws,
			"a year's outcome must not depend on how many years ran in front of it");
	}

	@Test
	void everyYearDrawsFromItsOwnStream() {
		Recorder recorder = new Recorder("census");
		run(AnnualPass.of(recorder), new CatchUpSpan(RegionState.FIRST_YEAR, 200));

		assertEquals(200, Set.copyOf(recorder.draws).size(),
			"two years produced the identical roll; they are sharing a stream");
	}

	@Test
	void theSameYearInADifferentRegionIsADifferentStream() {
		Recorder home = new Recorder("census");
		Recorder away = new Recorder("census");

		run(AnnualPass.of(home), new CatchUpSpan(300, 310), HOME);
		run(AnnualPass.of(away), new CatchUpSpan(300, 310), new RegionPos(4, -7));

		assertNotEquals(home.draws, away.draws);
	}

	/** §S5.3, at step granularity: a new History system must not re-roll the ones already there. */
	@Test
	void addingAStepDoesNotChangeWhatTheOtherStepsRoll() {
		Recorder aloneCensus = new Recorder("census");
		run(AnnualPass.of(aloneCensus), new CatchUpSpan(300, 340));

		Recorder census = new Recorder("census");
		Recorder wars = new Recorder("wars");
		run(AnnualPass.of(census, wars), new CatchUpSpan(300, 340));

		assertEquals(aloneCensus.draws, census.draws);
		assertNotEquals(census.draws, wars.draws, "two steps in one year must not share a stream");
	}

	@Test
	void stepsRunInTheOrderTheyWereDeclared() {
		List<String> order = new ArrayList<>();
		AnnualStep first = step("first", (region, random, year) -> order.add("first:" + year));
		AnnualStep second = step("second", (region, random, year) -> order.add("second:" + year));

		run(AnnualPass.of(first, second), new CatchUpSpan(0, 2));

		assertEquals(List.of("first:1", "second:1", "first:2", "second:2"), order);
	}

	@Test
	void twoStepsCannotShareAName() {
		assertThrows(IllegalArgumentException.class,
			() -> AnnualPass.of(new Recorder("census"), new Recorder("census")));
	}

	@Test
	void aStepWritesIntoTheRegionItWasHandedAndTheWholePassIsReproducible() {
		AnnualStep births = step("births", (region, random, year) -> {
			if (random.nextInt(4) == 0) {
				region.nextFigureId();
			}
		});

		GeneratedRegion first = generate(AnnualPass.of(births), new CatchUpSpan(0, 400));
		GeneratedRegion second = generate(AnnualPass.of(births), new CatchUpSpan(0, 400));

		assertEquals(first, second);
	}

	/** Fail loudly (CLAUDE.md): a broken year surfaces, it does not become a quiet gap in history. */
	@Test
	void aStepThatThrowsFailsThePass() {
		AnnualStep broken = step("broken", (region, random, year) -> {
			if (year == 42) {
				throw new IllegalStateException("no");
			}
		});

		assertThrows(IllegalStateException.class,
			() -> run(AnnualPass.of(broken), new CatchUpSpan(0, 100)));
	}

	/**
	 * <b>§A1's second scope, in production rather than in a harness.</b> The standard pass is the
	 * annual cycle — the same twelve stages global history runs — and a region's years now go
	 * through it instead of through nothing.
	 *
	 * <p>What it produces is a separate question and today the answer is nothing, because no region
	 * has any sites or people in it to step (§S3, §S7). That is why this asserts the machine ran and
	 * not what came out of it: a test that demanded literature here would be asserting against a gap
	 * that belongs to another system, and would fail for a reason this pass cannot fix.
	 */
	@Test
	void theStandardPassRunsTheAnnualCycle() {
		List<AnnualStep> steps = AnnualPass.standard().steps();

		assertEquals(List.of(AnnualCycleStep.NAME), steps.stream().map(AnnualStep::name).toList());
		assertEquals(150, run(AnnualPass.standard(), new CatchUpSpan(300, 450)));
	}

	/**
	 * The step that runs a machine underneath it takes the scope, not a stream drawn from it, and
	 * says so rather than quietly sharing one (§S5.3).
	 */
	@Test
	void theCycleStepRefusesASingleSharedStream() {
		RegionScratch scratch = new RegionScratch(HOME, HOME.id(WORLD_SEED), true);

		assertThrows(UnsupportedOperationException.class,
			() -> new AnnualCycleStep().run(scratch, RandomSource.create(1), 300));
	}

	private static int run(AnnualPass pass, CatchUpSpan owed) {
		return run(pass, owed, HOME);
	}

	private static int run(AnnualPass pass, CatchUpSpan owed, RegionPos pos) {
		RegionScratch scratch = new RegionScratch(pos, pos.id(WORLD_SEED), SKELETON.isCivilized(pos));

		try (RandomScope region = RandomScope.root(seedOf(pos), pos.toString())) {
			return pass.run(scratch, region, owed);
		}
	}

	private static GeneratedRegion generate(AnnualPass pass, CatchUpSpan owed) {
		return RegionGenerator.generate(HOME, seedOf(HOME), SKELETON, owed, RegionTables.NONE, pass);
	}

	private static long seedOf(RegionPos pos) {
		return RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z());
	}

	private static AnnualStep step(String name, Body body) {
		return new AnnualStep() {
			@Override
			public String name() {
				return name;
			}

			@Override
			public void run(RegionScratch region, RandomSource random, int year) {
				body.run(region, random, year);
			}
		};
	}

	/** What a named test step does; {@link AnnualStep} has two methods and so is not a lambda. */
	private interface Body {
		void run(RegionScratch region, RandomSource random, int year);
	}

	/** Records which years it saw and what it rolled in each of them. */
	private static final class Recorder implements AnnualStep {
		private final String name;
		private final List<Integer> years = new ArrayList<>();
		private final List<Integer> draws = new ArrayList<>();

		private Recorder(String name) {
			this.name = name;
		}

		@Override
		public String name() {
			return name;
		}

		@Override
		public void run(RegionScratch region, RandomSource random, int year) {
			years.add(year);
			draws.add(random.nextInt(Integer.MAX_VALUE));
		}
	}
}
