package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.CivCensusRecord;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * {@link CivilizationCount}'s constants against the census they claim to come from.
 *
 * <p><b>Why this test exists.</b> {@link CivilizationCount} cannot read the census record: it is
 * main source and the record is a test resource, and a shipped jar has no business carrying a
 * fixture's output. So the constants stay literals — and a literal with a javadoc naming its census
 * is exactly the shape that went stale twice in the byte-cost fixture, because prose cannot be
 * re-run. This closes it from the other side, the same way {@code SizingConstantsCensusTest} does
 * for the population rates.
 *
 * <p>What it pins is the <b>band</b> rather than any one number. The claim in the derivation is not
 * "the cap is nine"; it is "the cap is the value that puts DF's shape — three distinct counts, the
 * top two-thirds of the ladder flat — on the ladder our worlds actually make". A retune that keeps
 * the shape passes here, and one that smooths the curve fails, which is the standing rule §2.1
 * exists to hold.
 */
class CivilizationCountTest {
	private static final Logger LOG = LoggerFactory.getLogger("dwarfcraft-sizing");

	private static final CivCensusRecord CENSUS = CivCensusRecord.load();

	/** §S3.2.2's dormant per-template quota: a race leaves the pool once this many civs exist. */
	private static final int PER_TEMPLATE_QUOTA = 100;

	/**
	 * The band on the measured ladder: three distinct counts, the bottom two rungs on the floor, the
	 * top six at the cap.
	 *
	 * <p>This is the whole of what was ported from DF, and it is asserted rather than described
	 * because it is a shape and shapes drift one rung at a time. A cap of 11 would still look like a
	 * band and would have lifted the second rung off the floor.
	 */
	@Test
	void theBandIsNarrowAndFlatAcrossTheTopTwoThirds() {
		List<Integer> band = new ArrayList<>();

		for (CivCensusRecord.Rung rung : CENSUS.ladder()) {
			band.add(CivilizationCount.defaultForCivilizedRegions(rung.civilizedRegions()));
		}

		LOG.info("the band over {} is {}", CENSUS.describe(), band);

		Set<Integer> distinct = new LinkedHashSet<>(band);
		assertEquals(3, distinct.size(),
				() -> "the band has " + distinct.size() + " distinct counts and DF's has three: "
						+ band + ". A fourth is the smoothing §2.1 forbids; a second is a cap that "
						+ "swallowed the middle rung");

		int rungs = band.size();
		int atCap = 0;

		for (int i = rungs - 1; i >= 0 && band.get(i) == CivilizationCount.CAP; i--) {
			atCap++;
		}

		int flat = atCap;
		assertEquals(2 * rungs / 3, flat,
				() -> "the top " + flat + " of " + rungs + " rungs are at the cap and two thirds of "
						+ "them should be: " + band);
		assertEquals(CivilizationCount.FLOOR, band.getFirst(), () -> "the smallest world is not on "
				+ "the floor: " + band);
		assertEquals(CivilizationCount.FLOOR, band.get(1), () -> "the bottom of the ladder is not "
				+ "flat, so the floor is not binding and the band has a step DF's does not: " + band);
	}

	/**
	 * The menu's curve and a founded world land on the same band.
	 *
	 * <p>{@link CivilizationCount#defaultFor} reads the <em>expected</em> civilized regions, because
	 * the sizing menu has no seed yet; the census counts the ones four founded worlds actually held.
	 * The two disagree by a few percent per rung, and the band's steps are a third of the cap apart,
	 * so they should never disagree about a count. If they ever do, the default a player was shown
	 * is not the default their world would have got.
	 */
	@Test
	void theMenusExpectationAndTheFoundedWorldAgreeOnEveryRung() {
		for (CivCensusRecord.Rung rung : CENSUS.ladder()) {
			int measured = CivilizationCount.defaultForCivilizedRegions(rung.civilizedRegions());
			int expected = CivilizationCount.defaultFor(rung.shape());

			assertEquals(measured, expected, () -> rung.shape() + " founds " + rung.civilizedRegions()
					+ " civilized regions and the menu predicts a different band step for it; the "
					+ "count shown before creation is not the count the world would get");
		}
	}

	/**
	 * Nothing on the ladder asks for more capitals than it has settlements to seat them in, at the
	 * stated share of one in ten.
	 *
	 * <p>A civilization is placed at a founding site (§S3.3) and the placement loop fails outright
	 * when the terrain cannot support one (§S3.2.4), so the settlements a world founds are the hard
	 * ceiling and the share is the judgement inside it. The tightest rung is the smallest world,
	 * which is why the floor is the anchor the cap is derived from.
	 */
	@Test
	void noWorldAsksForMoreCapitalsThanItHasSettlementsToSeat() {
		for (CivCensusRecord.Rung rung : CENSUS.ladder()) {
			int count = CivilizationCount.defaultForCivilizedRegions(rung.civilizedRegions());

			assertTrue(count <= rung.sites(), () -> rung.shape() + " defaults to " + count
					+ " civilizations and founds " + rung.sites() + " settlements; placement would "
					+ "stall with nowhere left to put one");
			assertTrue(count * 10 <= rung.sites(), () -> rung.shape() + " defaults to " + count
					+ " civilizations among " + rung.sites() + " settlements, which is one capital "
					+ "in " + rung.sites() / count + " and over the stated one in ten");
		}
	}

	/**
	 * The floor is the number of peoples that can found a civilization, so the smallest world shows
	 * every one of them.
	 *
	 * <p>One of the two independent readings the floor was derived from — the other is the seating
	 * share above, and they agreed to the number. This is the one that moves: a fourth people
	 * declaring a civilization block changes what the smallest world owes the player, and it should
	 * fail here rather than quietly ship a world one people short.
	 */
	@Test
	void theFloorShowsEveryPeopleThatCanFoundACivilization() {
		assertEquals(foundingRaces(ShippedRaces.load()), CivilizationCount.FLOOR,
				"the floor and the number of peoples with a civilization block have come apart; "
						+ "the smallest world can no longer show every people it ships");
	}

	/**
	 * The dial's ceiling is the placement pool's, not a number copied off DF's own dial.
	 *
	 * <p>§S3.2.2's quota erases a race from the pool at 100 civilizations of it, so three peoples is
	 * 300 and the loop could seat no more however high the dial went. DF stops at 300 too, on five
	 * templates — the agreement is arithmetic, and this is the test that would catch it being read
	 * as a port when a fourth people lands.
	 */
	@Test
	void theCeilingIsWhatThePlacementPoolCouldSeat() {
		assertEquals(foundingRaces(ShippedRaces.load()) * PER_TEMPLATE_QUOTA, CivilizationCount.MAX,
				"the dial admits a count the placement pool could never seat, or refuses one it "
						+ "could; the quota and the number of peoples are what set this");
	}

	/** Every default the menu can show is a value the dial can hold. */
	@Test
	void everyDerivedDefaultIsOnTheDial() {
		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				int count = CivilizationCount.defaultFor(new WorldShape(size, density));

				assertTrue(CivilizationCount.isInRange(count),
						() -> size + "/" + density + " derives " + count + ", which is off the dial");
				assertTrue(count >= CivilizationCount.FLOOR && count <= CivilizationCount.CAP,
						() -> size + "/" + density + " derives " + count + ", outside the band");
			}
		}
	}

	/** Peoples that declare a civilization block (§S3.1) — the placement pool's whole membership. */
	private static int foundingRaces(Races races) {
		int founding = 0;

		for (Identifier id : races.ids()) {
			if (races.get(id).flatMap(Race::civilization).isPresent()) {
				founding++;
			}
		}

		return founding;
	}
}
