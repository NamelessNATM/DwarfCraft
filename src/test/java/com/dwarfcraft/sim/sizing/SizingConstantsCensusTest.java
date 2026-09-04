package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.CensusRecord;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The constants the sizing menu multiplies by, against the census they claim to come from.
 *
 * <p><b>Why this test exists.</b> {@link SizingConstants} cannot read the census record: it is main
 * source and the record is a test resource, and a shipped jar has no business carrying a fixture's
 * output. So the constants stay literals — and a literal with a javadoc naming its census is
 * exactly the shape that went stale twice in the byte-cost fixture, because prose cannot be re-run.
 *
 * <p>This closes it from the other side. The literals are still literals, but they are no longer
 * only checked by whoever remembers to check them: a census run rewrites the record, and the next
 * build fails here with both numbers in the message. That is not as good as reading the file — a
 * constant that is wrong is wrong for as long as nobody builds — but it is the difference between
 * drift that announces itself and drift that does not.
 *
 * <p>The tolerance is the census's own seed spread, and five percent still covers it — but not as
 * comfortably as it used to. Four seeds put three of the four constants inside two percent and
 * {@code BEASTS_PER_REGION_YEAR} at six (0.1307 to 0.1391), because the beast floor is a per-region
 * minimum and how many regions sit under it is a property of the draw.
 *
 * <p>That is survivable rather than lucky, because the comparison is seed-stable by construction:
 * {@code FoundingCensusTest} refuses to rewrite the record at anything but the shipped seed, so the
 * record this reads is always the same world and the literals are always that world's. The spread
 * bounds how far a constant may be from a <em>re-derivation</em>, not how far this test may drift.
 * A change large enough to matter to a save-size estimate is far outside either.
 */
class SizingConstantsCensusTest {
	private static final Logger LOG = LoggerFactory.getLogger("dwarfcraft-sizing");

	/** One seed's draw against another's, which the census puts at up to six percent. */
	private static final double SEED_SPREAD = 0.05;

	private static final CensusRecord CENSUS = CensusRecord.load();

	@Test
	void thePopulationRatesAreTheOnesTheCensusMeasured() {
		LOG.info("checking SizingConstants against {}", CENSUS.describe());

		assertClose("FIGURES_PER_SITE_YEAR", SizingConstants.FIGURES_PER_SITE_YEAR,
				CENSUS.civilizedPerSiteYear());
		assertClose("BEASTS_PER_REGION_YEAR", SizingConstants.BEASTS_PER_REGION_YEAR,
				CENSUS.beastsPerRegionYear());
	}

	/**
	 * The shares that turn a simulated population into a recorded one — the correction F2b made,
	 * and the pair most likely to move next, since Substrate open item 3 is a plan to narrow the
	 * cut that produced them.
	 */
	@Test
	void theRecordedSharesAreTheOnesTheCensusMeasured() {
		assertClose("RECORDED_SHARE_OF_CIVILIZED", SizingConstants.RECORDED_SHARE_OF_CIVILIZED,
				CENSUS.recordedShareCivilized());
		assertClose("RECORDED_SHARE_OF_BEASTS", SizingConstants.RECORDED_SHARE_OF_BEASTS,
				CENSUS.recordedShareBeasts());
	}

	/**
	 * The estimate composed from all of them, against the founding it describes. Every constant
	 * above can be individually right and the composition still wrong — which is what F2b found:
	 * two of the terms were correct and the population they multiplied was the wrong one.
	 */
	@Test
	void theEstimateLandsOnTheFoundingItIsComposedFrom() {
		SizingEstimate estimate = new WorldShape(WorldSize.MEDIUM, CivDensity.NORMAL)
				.over(CENSUS.years()).estimate();

		// The menu is over its own expected region count rather than this seed's, so the two are
		// normalised per civilized region before being compared.
		double estimated = estimate.recordedFigures() / (double) estimate.civilizedRegions();
		double measured = CENSUS.recordedFiguresPerRegion();

		LOG.info("menu estimates {} recorded figures over {} civilized regions ({} per region); "
						+ "{} measured {} per region",
				estimate.recordedFigures(), estimate.civilizedRegions(),
				String.format("%.1f", estimated), CENSUS.describe(),
				String.format("%.1f", measured));

		assertEquals(measured, estimated, measured * 0.1,
				"the menu's recorded population has drifted from the founding it is composed from");
	}

	/** A recorded population above a simulated one is arithmetic that cannot be right. */
	@Test
	void nothingRecordsMorePeopleThanItSimulates() {
		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				SizingEstimate estimate = new WorldShape(size, density).over(300).estimate();

				assertTrue(estimate.recordedFigures() <= estimate.figures(),
						() -> size + "/" + density + " records " + estimate.recordedFigures()
								+ " of " + estimate.figures() + " simulated figures");
				assertTrue(estimate.recordedFigures() > 0, "a founded world recorded nobody");
			}
		}
	}

	private static void assertClose(String constant, double held, double measured) {
		LOG.info("{} = {} against the census's {}", constant, held, String.format("%.4f", measured));
		assertEquals(measured, held, Math.abs(measured) * SEED_SPREAD,
				() -> constant + " is " + held + " and " + CENSUS.describe() + " measures " + measured
						+ "; re-derive the constant or say in its javadoc why the census disagrees");
	}
}
