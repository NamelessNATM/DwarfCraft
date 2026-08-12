package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
		assertEquals(10.0, (double) fiveHundred.figuresHigh() / fifty.figuresHigh(), 0.01);
		assertTrue(fiveHundred.bytesHigh() > fifty.bytesHigh() * 9,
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

		assertEquals(0, estimate.figuresLow());
		assertEquals(0, estimate.figuresHigh());
		assertEquals(0, estimate.scopeYears());
		assertEquals(GenerationTime.SECONDS, estimate.generationTime());
		assertTrue(estimate.civilizedRegions() > 1, "the map still exists; only its history does not");
	}

	/**
	 * §S7.1b: cost scales with site count, not area. A small dense world and a large sparse one can
	 * cost the same, which is the whole reason the two dials are separate.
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

		// ...and the byte cost tracks sites, not the ground between them.
		double perSiteSmall = (double) smallCrowded.bytesHigh() / smallCrowded.sites();
		double perSiteLarge = (double) largeSparse.bytesHigh() / largeSparse.sites();
		assertEquals(perSiteSmall, perSiteLarge, perSiteSmall * 0.05);
	}

	/**
	 * The size estimate carries its uncertainty rather than hiding it. The population model spans
	 * the census figure and the hottest region-scale run observed, and a single number would be a
	 * claim the mod cannot support.
	 */
	@Test
	void theSizeEstimateIsARangeAndSaysSoWidely() {
		SizingEstimate estimate = new WorldShape(WorldSize.MEDIUM, CivDensity.NORMAL).over(300).estimate();

		assertTrue(estimate.figuresHigh() > estimate.figuresLow(),
				"a single-valued population estimate is a precision claim nothing supports");
		assertTrue(estimate.bytesHigh() > estimate.bytesLow() * 5,
				"the band collapsed; either it was narrowed without measuring, or the anchors moved");
		assertTrue(estimate.describeWorldData().contains("–"), "the menu must show a range");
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
