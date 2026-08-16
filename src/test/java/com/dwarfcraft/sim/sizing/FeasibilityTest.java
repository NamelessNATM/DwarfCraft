package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * The hardware check: three bands, a recommendation, and no refusals.
 */
class FeasibilityTest {
	private static final Logger LOG = LoggerFactory.getLogger("dwarfcraft-sizing");

	private static final long GIGABYTE = 1024L * 1024 * 1024;

	/** A machine with plenty of everything. */
	private static Hardware roomy() {
		return new Hardware(8 * GIGABYTE, 16, 4, 500 * GIGABYTE);
	}

	/** A machine on vanilla's default heap with a nearly full disk. */
	private static Hardware modest() {
		return new Hardware(2 * GIGABYTE, 4, 3, 4 * GIGABYTE);
	}

	/**
	 * A machine the largest world on the ladder genuinely does not fit on: a 128 MB heap, well below
	 * what vanilla itself asks for.
	 *
	 * <p>It takes one, and it takes a smaller one every time the estimate gets more honest. Against
	 * the falsified population model the worst corner came to tens of millions of figures and warned
	 * on any machine; measured (§E6) it was 660,000 figures and about 250 MB of heap, and this was
	 * a 256 MB machine. Charging heap only for the figures a founding actually records — F2b, on the
	 * census at seed {@code 0x5eed0fdec15105} — takes the same corner to 147 MB, and 256 MB stopped
	 * being cramped. The warning path is still real and still has to work; this is the hardware that
	 * now reaches it.
	 */
	private static Hardware cramped() {
		return new Hardware(128 * 1024 * 1024L, 2, 1, 2 * GIGABYTE);
	}

	@Test
	void asmallWorldIsComfortableOnAModestMachine() {
		SizingEstimate small = new WorldShape(WorldSize.SMALL, CivDensity.SPARSE).over(100).estimate();
		Feasibility.Assessment assessment = Feasibility.assess(small, modest());

		LOG.info("small/sparse at 100 years on a 2 GB machine: {} — {}",
				assessment.band().description(), assessment.reason());

		assertEquals(Feasibility.Band.COMFORTABLE, assessment.band());
		assertTrue(assessment.recommendedMaximum().isEmpty(),
				"a comfortable world needs no recommendation");
	}

	/**
	 * The corner §S7.1c names, on a machine that cannot hold it. It warns, it explains, and it names
	 * something smaller — it does not refuse.
	 */
	@Test
	void theWorstCornerWarnsOnACrampedMachineAndStillNamesAnAlternative() {
		SizingEstimate worst = new WorldShape(WorldSize.LARGE, CivDensity.CROWDED).over(1000).estimate();
		Feasibility.Assessment assessment = Feasibility.assess(worst, cramped());

		LOG.info("large/crowded at 1000 years on a 128 MB machine: {} — {}; recommended instead: {}",
				assessment.band().description(), assessment.reason(),
				assessment.recommendedMaximum().map(Object::toString).orElse("nothing on the ladder"));

		assertEquals(Feasibility.Band.ABOVE_RECOMMENDED, assessment.band());
		assertNotNull(assessment.reason());
		assertTrue(!assessment.reason().isBlank(), "a warning with no reason is not a warning");
	}

	/**
	 * The measurement, read as a player would feel it: the biggest world the menu offers is
	 * comfortable on an ordinary machine (§E6).
	 *
	 * <p>This is the falsification's consequence and the reason it had to be measured. The menu used
	 * to warn about a world that would have held tens of millions of figures; that world does not
	 * exist. Pinned loosely — the constants may be re-measured — because a warning that fires on
	 * every large world again is the estimate having drifted back into fiction, and it should fail
	 * here rather than in front of a player.
	 */
	@Test
	void theLargestWorldOnTheLadderFitsOnAnOrdinaryMachine() {
		SizingEstimate worst = new WorldShape(WorldSize.LARGE, CivDensity.CROWDED).over(1000).estimate();
		Feasibility.Assessment assessment = Feasibility.assess(worst, modest());

		LOG.info("large/crowded at 1000 years on a 2 GB machine: {} — {} ({} figures simulated, "
						+ "{} recorded)",
				assessment.band().description(), assessment.reason(), worst.figures(),
				worst.recordedFigures());

		assertEquals(Feasibility.Band.COMFORTABLE, assessment.band(),
				() -> "the worst corner warns again at " + worst.figures() + " figures; against the "
						+ "measured population rate it is about 660,000 and comfortable");
	}

	/** The recommendation, when there is one, has to be a world that actually is comfortable. */
	@Test
	void theRecommendedMaximumIsItselfComfortable() {
		for (Hardware hardware : new Hardware[] {roomy(), modest(), cramped()}) {
			for (int years : new int[] {50, 300, 1000}) {
				SizingEstimate worst =
						new WorldShape(WorldSize.LARGE, CivDensity.CROWDED).over(years).estimate();

				Feasibility.assess(worst, hardware).recommendedMaximum().ifPresent(recommended -> {
					assertEquals(years, recommended.preHistoryYears(),
							"the recommendation must hold the year dial where the player left it");
					assertEquals(Feasibility.Band.COMFORTABLE,
							Feasibility.assess(recommended.estimate(), hardware).band(),
							() -> "recommended " + recommended + ", which is not comfortable either");
				});
			}
		}
	}

	/** Bands are monotonic: the same machine cannot find a bigger world easier. */
	@Test
	void aBiggerWorldIsNeverAnEasierOne() {
		Feasibility.Band previous = Feasibility.Band.COMFORTABLE;

		for (int years : new int[] {0, 50, 100, 300, 500, 1000}) {
			Feasibility.Band band = Feasibility.assess(
					new WorldShape(WorldSize.LARGE, CivDensity.CROWDED).over(years).estimate(),
					cramped()).band();

			assertTrue(band.compareTo(previous) >= 0,
					() -> "a longer pre-history reported an easier band at " + years + " years");
			previous = band;
		}
	}

	/**
	 * A sandbox that will not answer about the disk must not read as a full one — the world would be
	 * warned about for a reason that does not exist.
	 */
	@Test
	void anUnknownDiskIsNotJudged() {
		Hardware blind = new Hardware(8 * GIGABYTE, 8, 4, Hardware.UNKNOWN_DISK);
		SizingEstimate small = new WorldShape(WorldSize.SMALL, CivDensity.SPARSE).over(100).estimate();

		assertTrue(!blind.knowsDisk());
		assertEquals(Feasibility.Band.COMFORTABLE, Feasibility.assess(small, blind).band());
		assertTrue(blind.describe().contains("unknown"));
	}

	/** Detection reads the machine the tests are running on, and every number is usable. */
	@Test
	void detectionReportsSomethingUsableAboutThisMachine() {
		Hardware here = Hardware.detect(Path.of("."));

		LOG.info("this machine: {}", here.describe());

		assertTrue(here.maxHeapBytes() > 0);
		assertTrue(here.processors() >= 1);
		assertTrue(here.usableWorkers() >= 1
				&& here.usableWorkers() <= com.dwarfcraft.sim.region.RegionGenerationPool.MAX_WORKERS,
				"the worker count is a cap on the pool and has to be a legal size for it");
	}
}
