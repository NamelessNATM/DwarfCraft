package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the sizing menu promises, checked against the rules it is supposed to follow.
 *
 * <p>These are properties of the model rather than golden numbers: an estimate that changes because
 * a constant was re-measured is the system working, and a test that pinned the output would have to
 * be edited every time it did — which is the same failure a benchmarked generation-time constant
 * would have had (see {@link GenerationTime}). What must not change is the shape: that the year dial
 * multiplies population, that density and boundary are separable, and that nothing is clamped
 * silently.
 */
class SizingEstimateTest {
	private static final Logger LOG = LoggerFactory.getLogger("dwarfcraft-sizing");

	/**
	 * §S7.1c, and the reason the year dial is on this screen at all: a 500-year crowded world and a
	 * 50-year crowded world are very different files.
	 *
	 * <p>An estimate that ignored pre-history length would report them identical, and it would do so
	 * at exactly the corner where being wrong costs the most — the largest, fullest, longest world
	 * the menu offers.
	 */
	@Test
	void theYearDialMovesTheEstimateAtTheCornerThatMatters() {
		WorldShape crowded = new WorldShape(WorldSize.LARGE, CivDensity.CROWDED);
		SizingEstimate fifty = crowded.over(50).estimate();
		SizingEstimate fiveHundred = crowded.over(500).estimate();

		LOG.info("large/crowded at 50 years: {} ({}); at 500 years: {} ({})",
				fifty.describeWorldData(), fifty.describeFigures(),
				fiveHundred.describeWorldData(), fiveHundred.describeFigures());

		// Ten times the history is ten times the people, and ten times the file.
		assertEquals(10.0, (double) fiveHundred.figures() / fifty.figures(), 0.01);
		assertTrue(fiveHundred.bytes() > fifty.bytes() * 9,
				"pre-history length barely moved the save size, which cannot be right");

		// And the boundary is untouched by it: years are people, not ground.
		assertEquals(fifty.civilizedRegions(), fiveHundred.civilizedRegions());
		assertEquals(fifty.blocksAcross(), fiveHundred.blocksAcross());
	}

	/**
	 * A world with no pre-history has no accumulated population and is an honestly empty record
	 * rather than a degenerate case (§A9). The estimate must say so instead of dividing by it.
	 */
	@Test
	void aWorldWithNoPreHistoryEstimatesToNoPeople() {
		SizingEstimate estimate = new WorldShape(WorldSize.LARGE, CivDensity.CROWDED).over(0).estimate();

		assertEquals(0, estimate.figures());
		assertEquals(0, estimate.scopeYears());
		assertEquals(GenerationTime.SECONDS, estimate.generationTime());
		assertTrue(estimate.civilizedRegions() > 1, "the map still exists; only its history does not");
	}

	/**
	 * §S7.1b: cost scales with population, not area — and the population it scales with is sites
	 * <em>and</em> civilized regions, which is what the beast measurement changed (§E6). A small
	 * dense world and a large sparse one are no longer the same cost, but they are far closer to
	 * each other than their maps are, which is the reason the two dials are separate.
	 */
	@Test
	void costFollowsSitesRatherThanArea() {
		SizingEstimate smallCrowded = new WorldShape(WorldSize.SMALL, CivDensity.CROWDED).over(300).estimate();
		SizingEstimate largeSparse = new WorldShape(WorldSize.LARGE, CivDensity.SPARSE).over(300).estimate();

		LOG.info("small/crowded: {} blocks, {} sites, {}; large/sparse: {} blocks, {} sites, {}",
				smallCrowded.blocksAcross(), smallCrowded.sites(), smallCrowded.describeWorldData(),
				largeSparse.blocksAcross(), largeSparse.sites(), largeSparse.describeWorldData());

		// Wildly different maps...
		assertTrue(largeSparse.blocksAcross() > smallCrowded.blocksAcross() * 2);

		// ...and the byte cost tracks the population, not the ground between them. Per *site* it no
		// longer matches, and that is the measurement rather than a regression: a sparse world runs
		// half a settlement to a region and pays for every region's beasts anyway (§A6.5).
		//
		// Per *recorded* figure, because that is the denominator the per-figure cost was measured
		// over (F2b). Per simulated figure the two worlds genuinely differ, and it is not the
		// estimate drifting: a sparse world's population is nearly all beasts and fewer than a third
		// of those are ever written down, so it simulates far more people per byte than a crowded
		// one does. Asserting equality there would be asserting that the two shares are one share.
		double perFigureSmall = (double) smallCrowded.bytes() / smallCrowded.recordedFigures();
		double perFigureLarge = (double) largeSparse.bytes() / largeSparse.recordedFigures();
		assertEquals(perFigureSmall, perFigureLarge, perFigureSmall * 0.05);

		assertTrue(largeSparse.recordedFigures() < largeSparse.figures(),
				"a founding recorded everything it simulated, which no cut does (§S7.4)");

		// The two are no longer the same cost, and that is the measurement: a sparse world's regions
		// each pay for their beasts whether or not they hold a settlement, so cost follows regions
		// as well as sites. It still does not follow area — the map is 13 times the ground and 3
		// times the file, which is the separation §S7.1b is really about.
		double area = Math.pow(largeSparse.blocksAcross() / (double) smallCrowded.blocksAcross(), 2);
		double cost = largeSparse.bytes() / (double) smallCrowded.bytes();
		assertTrue(cost < area / 3.0,
				() -> "a map " + area + " times the ground cost " + cost + " times as much; cost "
						+ "has started following area");
	}

	/**
	 * The estimate is a number, and it is the number a founding actually produces (§E6).
	 *
	 * <p>It used to be a range, because the population model was a census guess and one hot run
	 * forty times apart. Both are gone. This is not a golden-number test — the constants may be
	 * re-measured — but the menu's figure must stay within the same order of magnitude as the
	 * founding it claims to describe, or the estimate has been edited away from its measurement.
	 */
	@Test
	void theEstimateIsTheMeasuredPopulationRatherThanABand() {
		SizingEstimate estimate = new WorldShape(WorldSize.MEDIUM, CivDensity.NORMAL).over(300).estimate();

		assertFalse(estimate.describeWorldData().contains("–"),
				"the menu is still showing a range; the population model is measured now");

		// The census this was measured from: ~614 sites, one to a region, ~48,000 figures over
		// three centuries. The menu is over its own expected region count rather than that seed's,
		// so this is a shape check, not an equality one.
		double perSiteYear = estimate.figures() / (double) estimate.sites() / 300.0;
		assertTrue(perSiteYear > 0.15 && perSiteYear < 0.45,
				() -> "the menu estimates " + perSiteYear + " figures per site-year against a "
						+ "founding that measured 0.26; the estimate has drifted from its census");
	}

	/** Both dials move the world, and they move different parts of it. */
	@Test
	void bothDialsMoveTheEstimateAndTheyMoveDifferentThings() {
		SizingEstimate base = new WorldShape(WorldSize.MEDIUM, CivDensity.NORMAL).over(300).estimate();
		SizingEstimate bigger = new WorldShape(WorldSize.LARGE, CivDensity.NORMAL).over(300).estimate();
		SizingEstimate fuller = new WorldShape(WorldSize.MEDIUM, CivDensity.CROWDED).over(300).estimate();

		assertTrue(bigger.blocksAcross() > base.blocksAcross(), "size must move the boundary");
		assertEquals(base.blocksAcross(), fuller.blocksAcross(), "density must not move the boundary");
		assertTrue(fuller.sites() > base.sites(), "density must move how full the world is");
		assertTrue(bigger.sites() > base.sites(), "a bigger world at the same density holds more");
	}

	/** Every ladder step is a distinct world; a dial with a step that does nothing is a lie. */
	@Test
	void everyStepOfEveryLadderIsADifferentWorld() {
		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				SizingEstimate estimate = new WorldShape(size, density).over(300).estimate();

				LOG.info("{}/{}: {}, {} sites, {} civilizations, founding {}, {}",
						size.getSerializedName(), density.getSerializedName(),
						estimate.describeDimensions(), estimate.sites(), estimate.civilizations(),
						estimate.generationTime().description(), estimate.describeWorldData());

				for (WorldSize otherSize : WorldSize.values()) {
					for (CivDensity otherDensity : CivDensity.values()) {
						if (size == otherSize && density == otherDensity) {
							continue;
						}

						assertNotEquals(estimate,
								new WorldShape(otherSize, otherDensity).over(300).estimate());
					}
				}
			}
		}
	}

	/**
	 * §S7.1b's reference points, as the menu would report them: a modest world founds in seconds,
	 * and the 200-player configuration founds in minutes.
	 */
	@Test
	void theDesignNotesReferencePointsLandWhereTheySay() {
		SizingEstimate modest = new WorldShape(WorldSize.SMALL, CivDensity.NORMAL).over(300).estimate();
		SizingEstimate host = WorldSizing.forPlayers(200, 300).sizing().estimate();

		LOG.info("modest world: founding {}, {}; 200-player world: {} sites, founding {}, {}",
				modest.generationTime().description(), modest.describeWorldData(),
				host.sites(), host.generationTime().description(), host.describeWorldData());

		assertEquals(GenerationTime.SECONDS, modest.generationTime());
		assertEquals(GenerationTime.MINUTES, host.generationTime());

		// §S7.1b quotes roughly 1,400 sites for that configuration. The ladder was derived from
		// that number, so this is the check that the derivation survived being turned into an enum.
		assertTrue(host.sites() > 1_000 && host.sites() < 2_000,
				() -> "the 200-player world came out at " + host.sites() + " sites against §S7.1b's "
						+ "~1,400; the size ladder no longer matches what it was derived from");
	}
}
