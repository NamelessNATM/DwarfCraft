package com.dwarfcraft.sim.territory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * T3.3 and F2.7: the two stamps, and the store they land in (§S3.4, §59.11).
 *
 * <p>What is asserted here is the mechanism and not the radius — {@code TerritoryRadiusTest} owns
 * the number, because it is a measurement and this is a test of what the measurement is applied to.
 */
class TerritoryTest {
	private static final long SEED = 0x3C1F_0003L;

	private static final CivId ONE = CivId.of(SEED, 0);

	private static final CivId TWO = CivId.of(SEED, 1);

	/**
	 * The pair, and the difference between them is the whole entry (§59.11): a site reaches a disc
	 * and holds the one region it stands in.
	 */
	@Test
	void aSiteReachesADiscAndHoldsTheRegionItStandsIn() {
		RegionPos site = new RegionPos(1, -2);
		TerritoryStamp.Stamp stamp = TerritoryStamp.of(site, extent(10));

		assertEquals(Set.of(site), stamp.territory(),
				"a site holds its own region and no other ground");
		assertEquals(TerritoryStamp.disc(site, extent(10)), stamp.influence());
		assertTrue(stamp.influence().size() > stamp.territory().size(),
				"the disc and the tile came out the same size, which is the copy §S3.4.3 refused to "
						+ "build a second store for");
	}

	/** The disc is a square of the radius around the site, and the site is inside its own reach. */
	@Test
	void aDiscIsTheRadiusSquareAroundTheSite() {
		Set<RegionPos> reached = TerritoryStamp.disc(new RegionPos(0, 0), 2, extent(10));

		assertEquals(25, reached.size(), "a radius-2 disc is 5 by 5 regions");
		assertTrue(reached.contains(new RegionPos(0, 0)), "a civilization does not reach its own site");
		assertTrue(reached.contains(new RegionPos(2, -2)), "the corner of the square is not reached");
		assertFalse(reached.contains(new RegionPos(3, 0)), "the disc reaches past its radius");
	}

	/** Radius zero is a civilization reaching exactly where it stands. Legal, and not an error. */
	@Test
	void aDiscOfNoRadiusIsTheSiteAlone() {
		assertEquals(Set.of(new RegionPos(4, -1)),
				TerritoryStamp.disc(new RegionPos(4, -1), 0, extent(10)));
	}

	@Test
	void aNegativeRadiusIsRefusedRatherThanClampedToNothing() {
		assertThrows(IllegalArgumentException.class,
				() -> TerritoryStamp.disc(new RegionPos(0, 0), -1, extent(10)));
	}

	/**
	 * Clipped to the civilized world (§S3.4). A site on the frontier reaches less than one in the
	 * interior, because there is less world there — not because anything contested it.
	 */
	@Test
	void aDiscStopsAtTheEdgeOfTheCivilizedWorld() {
		CivilizedExtent extent = extent(3);
		Set<RegionPos> reached = TerritoryStamp.disc(new RegionPos(3, 3), 2, extent);

		for (RegionPos region : reached) {
			assertTrue(extent.contains(region), region + " is reached and is not civilized");
		}

		assertEquals(9, reached.size(), "a corner site reaches the quarter of its square that exists");
	}

	/**
	 * A site outside the civilized world stamps nothing at all — not even the ground under it. Out
	 * there is ordinary Minecraft, where nothing owns anything (§S4.1).
	 */
	@Test
	void aSiteOutsideTheCivilizedWorldStampsNothing() {
		TerritoryStamp.Stamp stamp = TerritoryStamp.of(new RegionPos(9, 9), extent(2));

		assertTrue(stamp.isEmpty());
		assertSame(Territory.EMPTY, Territory.EMPTY.with(ONE, stamp));
	}

	/** A region outside the extent is reached by nobody, whoever is seated next to it. */
	@Test
	void nothingIsClaimedOutsideTheCivilizedWorld() {
		Territory territory = Territory.EMPTY.with(ONE,
				new TerritoryStamp.Stamp(Set.of(), TerritoryStamp.disc(new RegionPos(2, 2), 4, extent(2))));

		assertTrue(territory.influencers(new RegionPos(3, 3)).isEmpty());
		assertEquals(25, territory.of(ONE).orElseThrow().influence().size(),
				"the whole extent should be reached");
	}

	/**
	 * Overlap is the ordinary case and nothing resolves it (§S3.4): no diffusion, no contest, no
	 * border pressure. Two civilizations founded close enough both reach what is between them.
	 */
	@Test
	void twoCivilizationsCanReachTheSameRegionAndNeitherWins() {
		CivilizedExtent extent = extent(10);
		Territory territory = Territory.EMPTY
				.with(ONE, TerritoryStamp.of(new RegionPos(0, 0), extent))
				.with(TWO, TerritoryStamp.of(new RegionPos(3, 0), extent));

		assertEquals(List.of(ONE, TWO), territory.influencers(new RegionPos(2, 0)));
		assertEquals(List.of(ONE), territory.claimants(new RegionPos(0, 0)));
		assertEquals(List.of(TWO), territory.claimants(new RegionPos(3, 0)));
		assertEquals(List.of(), territory.claimants(new RegionPos(2, 0)),
				"a region inside both discs is held by whoever built there, and nobody did");
	}

	/**
	 * Two civilizations that founded in the same region both hold it. Nothing resolves that either —
	 * the tile index has no more of a contest step than the disc does.
	 */
	@Test
	void twoCivilizationsCanHoldTheSameRegion() {
		RegionPos shared = new RegionPos(0, 0);
		Territory territory = Territory.EMPTY
				.with(ONE, TerritoryStamp.of(shared, extent(10)))
				.with(TWO, TerritoryStamp.of(shared, extent(10)));

		assertEquals(List.of(ONE, TWO), territory.claimants(shared));
		assertEquals(1, territory.claimedRegions(), "overlap is counted once");
	}

	/**
	 * Append-only with no erase (§S3.4), in both indexes. Stamping again keeps everything already
	 * claimed, which is also what makes an interrupted founding safe to re-commit.
	 */
	@Test
	void stampingIsAUnionAndNothingIsEverGivenUp() {
		CivilizedExtent extent = extent(10);
		TerritoryStamp.Stamp first = TerritoryStamp.of(new RegionPos(0, 0), extent);
		TerritoryStamp.Stamp second = TerritoryStamp.of(new RegionPos(9, 9), extent);

		Territory territory = Territory.EMPTY.with(ONE, first).with(ONE, second);
		Territory.Holding holding = territory.of(ONE).orElseThrow();

		assertEquals(1, territory.holdings().size(), "a second stamp opened a second holding");
		assertEquals(Set.of(new RegionPos(0, 0), new RegionPos(9, 9)), holding.territory(),
				"a civilization with two settlements holds two regions");
		assertTrue(holding.influence().containsAll(first.influence()));
		assertTrue(holding.influence().containsAll(second.influence()));

		assertEquals(territory, territory.with(ONE, first),
				"re-stamping what is already claimed changed the record");
	}

	/** A civilization with no claim holds no row, rather than a row holding nothing. */
	@Test
	void aCivilizationThatClaimsNothingHasNoHolding() {
		assertSame(Territory.EMPTY, Territory.EMPTY.with(ONE, TerritoryStamp.Stamp.NOTHING));
		assertTrue(Territory.EMPTY.of(ONE).isEmpty());
		assertFalse(Territory.EMPTY.claims(ONE, new RegionPos(0, 0)));
		assertFalse(Territory.EMPTY.influences(ONE, new RegionPos(0, 0)));
	}

	/**
	 * Ground held is never ground unreached — every disc contains its own tile, so a holding that
	 * broke it was not built by a stamp (a hand-edited save, or a second writer).
	 */
	@Test
	void aCivilizationCannotHoldGroundItDoesNotReach() {
		assertThrows(IllegalArgumentException.class,
				() -> new Territory.Holding(ONE, Set.of(new RegionPos(0, 0)), Set.of()));
		assertThrows(IllegalArgumentException.class,
				() -> new TerritoryStamp.Stamp(Set.of(new RegionPos(0, 0)), Set.of()));
	}

	@Test
	void aClaimSurvivesTheSaveUnchanged() {
		Territory territory = Territory.EMPTY
				.with(ONE, TerritoryStamp.of(new RegionPos(0, 0), extent(10)))
				.with(TWO, TerritoryStamp.of(new RegionPos(-4, 2), extent(10)));

		Territory read = Territory.CODEC
				.parse(JsonOps.INSTANCE, Territory.CODEC.encodeStart(JsonOps.INSTANCE, territory)
						.getOrThrow())
				.getOrThrow();

		assertEquals(territory, read);
		assertEquals(territory.claimedRegions(), read.claimedRegions());
		assertEquals(territory.influencedRegions(), read.influencedRegions());
	}

	/** An unchanged claim has to encode to identical bytes, whatever order the sets iterate in. */
	@Test
	void aClaimEncodesTheSameWayTwice() {
		TerritoryStamp.Stamp stamp = TerritoryStamp.of(new RegionPos(1, 1), extent(10));
		Territory one = Territory.EMPTY.with(ONE, stamp);
		Territory other = Territory.EMPTY.with(ONE, new TerritoryStamp.Stamp(
				new HashSet<>(stamp.territory()), new HashSet<>(stamp.influence())));

		assertEquals(Territory.CODEC.encodeStart(JsonOps.INSTANCE, one).getOrThrow(),
				Territory.CODEC.encodeStart(JsonOps.INSTANCE, other).getOrThrow());
	}

	/** Two rows for one civilization would be a claim that disagreed with itself about its own size. */
	@Test
	void oneCivilizationCannotHoldTwoTerritories() {
		Territory.Holding holding = new Territory.Holding(ONE,
				Set.of(new RegionPos(0, 0)), Set.of(new RegionPos(0, 0)));

		assertThrows(IllegalArgumentException.class,
				() -> new Territory(List.of(holding, holding)));
	}

	/** A hand-edited save that lists a region twice is refused rather than silently deduplicated. */
	@Test
	void aSaveThatClaimsARegionTwiceIsRefused() {
		Territory territory = Territory.EMPTY
				.with(ONE, TerritoryStamp.of(new RegionPos(0, 0), extent(10)));
		JsonElement encoded = Territory.CODEC.encodeStart(JsonOps.INSTANCE, territory).getOrThrow();

		JsonArray influence = encoded.getAsJsonObject().getAsJsonArray("holdings").get(0)
				.getAsJsonObject().getAsJsonArray("influence");
		influence.add(influence.get(0).deepCopy());

		assertTrue(Territory.CODEC.parse(JsonOps.INSTANCE, encoded).isError(),
				"a claim listing one region twice was read as a claim");
	}

	/** A square civilized world of the given radius in regions, every region inside it civilized. */
	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}
}
