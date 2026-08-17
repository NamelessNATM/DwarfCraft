package com.dwarfcraft.sim.territory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.CivCensusRecord;
import com.dwarfcraft.sim.harness.TerritoryRadiusDerivation;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;

/**
 * The shipped territory radius, derived again from the checked-in census on every build (§S3.4).
 *
 * <p>{@link TerritoryStamp#RADIUS_REGIONS} is a measurement and not a port, so the thing worth
 * failing a build over is not the number but whether the derivation still picks it. This recomputes
 * it from {@link CivCensusRecord} — the same file {@code CivilizationCountTest} reads — so a census
 * run that changes how much world our shapes have changes what this expects, and a radius left
 * behind by it fails here rather than in a world nobody measured.
 *
 * <p>{@link TerritoryRadiusDerivation} carries the argument and the one judgement in it.
 */
class TerritoryRadiusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(TerritoryRadiusTest.class);

	@Test
	void theShippedRadiusIsTheOneTheCensusPicks() {
		CivCensusRecord census = CivCensusRecord.load();
		int picked = TerritoryRadiusDerivation.pick(census);

		assertEquals(picked, TerritoryStamp.RADIUS_REGIONS,
				"the census picks a radius of " + picked + " regions and the build stamps "
						+ TerritoryStamp.RADIUS_REGIONS + "; the number is read off the "
						+ census.describe() + " and not chosen");
	}

	/**
	 * The interval the derivation admits, reported rather than asserted — §S3.2.1a's shape, where the
	 * measurement is the interval and the number is the middle of it.
	 *
	 * <p>What is asserted is only that the pick is a strict winner: a radius that tied with its
	 * neighbour would mean the ladders match at a point the derivation cannot resolve, and the
	 * shipped number would be a coin toss wearing a measurement's clothes.
	 */
	@Test
	void theNeighboursOfTheRadiusAreFurtherOutThanItIs() {
		CivCensusRecord census = CivCensusRecord.load();
		int radius = TerritoryRadiusDerivation.pick(census);
		CivCensusRecord.Rung middle = TerritoryRadiusDerivation.middleRung(census);

		LOGGER.info("territory radius, derived from the {}: DF's middle world claims {} times its "
						+ "map area per civilization; ours is {} at {} civilized regions and {} "
						+ "civilizations", census.describe(),
				String.format(Locale.ROOT, "%.2f", TerritoryRadiusDerivation.dfMiddleRatio()),
				middle.shape(), middle.civilizedRegions(), middle.civilizations());

		for (int candidate = Math.max(1, radius - 2); candidate <= radius + 2; candidate++) {
			LOGGER.info("  radius {} regions: {} regions claimed per civilization, ratio {} ({} of "
							+ "DF's){}", candidate,
					TerritoryRadiusDerivation.claimRegions(candidate),
					String.format(Locale.ROOT, "%.2f",
							TerritoryRadiusDerivation.ratio(middle, candidate)),
					String.format(Locale.ROOT, "%.2fx", TerritoryRadiusDerivation.error(census,
							candidate)),
					candidate == radius ? " <- shipped" : "");
		}

		double shipped = Math.abs(Math.log(TerritoryRadiusDerivation.error(census, radius)));

		assertTrue(shipped < Math.abs(Math.log(TerritoryRadiusDerivation.error(census, radius - 1))),
				"the radius below ships as good a match as the shipped one");
		assertTrue(shipped < Math.abs(Math.log(TerritoryRadiusDerivation.error(census, radius + 1))),
				"the radius above ships as good a match as the shipped one");
	}
}
