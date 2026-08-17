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
 * T3.3: the stamp, and the store it lands in (§S3.4).
 *
 * <p>What is asserted here is the mechanism and not the radius — {@code TerritoryRadiusTest} owns
 * the number, because it is a measurement and this is a test of what the measurement is applied to.
 */
class TerritoryTest {
	private static final long SEED = 0x3C1F_0003L;

	private static final CivId ONE = CivId.of(SEED, 0);

	private static final CivId TWO = CivId.of(SEED, 1);

	/** The stamp is a square of the radius around the seat, and the seat is inside its own claim. */
	@Test
	void aClaimIsTheRadiusSquareAroundTheSeat() {
		Set<RegionPos> claim = TerritoryStamp.around(new RegionPos(0, 0), 2, extent(10));

		assertEquals(25, claim.size(), "a radius-2 claim is 5 by 5 regions");
		assertTrue(claim.contains(new RegionPos(0, 0)), "a civilization does not claim its own seat");
		assertTrue(claim.contains(new RegionPos(2, -2)), "the corner of the square is not claimed");
		assertFalse(claim.contains(new RegionPos(3, 0)), "the claim reaches past its radius");
	}

	/** Radius zero is a civilization claiming exactly where it stands. Legal, and not an error. */
	@Test
	void aClaimOfNoRadiusIsTheSeatAlone() {
		assertEquals(Set.of(new RegionPos(4, -1)),
				TerritoryStamp.around(new RegionPos(4, -1), 0, extent(10)));
	}

	@Test
	void aNegativeRadiusIsRefusedRatherThanClampedToNothing() {
		assertThrows(IllegalArgumentException.class,
				() -> TerritoryStamp.around(new RegionPos(0, 0), -1, extent(10)));
	}

	/**
	 * Clipped to the civilized world (§S3.4). A seat on the frontier claims less than one in the
	 * interior, because there is less world there — not because anything contested it.
	 */
	@Test
	void aClaimStopsAtTheEdgeOfTheCivilizedWorld() {
		CivilizedExtent extent = extent(3);
		Set<RegionPos> claim = TerritoryStamp.around(new RegionPos(3, 3), 2, extent);

		for (RegionPos region : claim) {
			assertTrue(extent.contains(region), region + " is claimed and is not civilized");
		}

		assertEquals(9, claim.size(), "a corner seat claims the quarter of its square that exists");
	}

	/** A region outside the extent is claimed by nobody, whoever is seated next to it. */
	@Test
	void nothingIsClaimedOutsideTheCivilizedWorld() {
		Territory territory = Territory.EMPTY.with(ONE,
				TerritoryStamp.around(new RegionPos(2, 2), 4, extent(2)));

		assertTrue(territory.claimants(new RegionPos(3, 3)).isEmpty());
		assertEquals(25, territory.of(ONE).orElseThrow().size(), "the whole extent should be claimed");
	}

	/**
	 * Overlap is the ordinary case and nothing resolves it (§S3.4): no diffusion, no contest, no
	 * border pressure. Two civilizations seated close enough both claim what is between them.
	 */
	@Test
	void twoCivilizationsCanClaimTheSameRegionAndNeitherWins() {
		CivilizedExtent extent = extent(10);
		Territory territory = Territory.EMPTY
				.with(ONE, TerritoryStamp.around(new RegionPos(0, 0), 2, extent))
				.with(TWO, TerritoryStamp.around(new RegionPos(3, 0), 2, extent));

		assertEquals(List.of(ONE, TWO), territory.claimants(new RegionPos(2, 0)));
		assertEquals(List.of(ONE), territory.claimants(new RegionPos(0, 0)));
		assertEquals(List.of(TWO), territory.claimants(new RegionPos(5, 0)));
	}

	/**
	 * Append-only with no erase (§S3.4). Stamping again keeps everything already claimed, which is
	 * also what makes an interrupted founding safe to re-commit.
	 */
	@Test
	void stampingIsAUnionAndNothingIsEverGivenUp() {
		CivilizedExtent extent = extent(10);
		Set<RegionPos> first = TerritoryStamp.around(new RegionPos(0, 0), 1, extent);
		Set<RegionPos> second = TerritoryStamp.around(new RegionPos(5, 5), 1, extent);

		Territory territory = Territory.EMPTY.with(ONE, first).with(ONE, second);
		Territory.Holding holding = territory.of(ONE).orElseThrow();

		assertEquals(1, territory.holdings().size(), "a second stamp opened a second holding");
		assertEquals(18, holding.size());
		assertTrue(holding.regions().containsAll(first));
		assertTrue(holding.regions().containsAll(second));

		assertEquals(territory, territory.with(ONE, first),
				"re-stamping what is already claimed changed the record");
	}

	/** A civilization with no claim holds no row, rather than a row holding nothing. */
	@Test
	void aCivilizationThatClaimsNothingHasNoHolding() {
		assertSame(Territory.EMPTY, Territory.EMPTY.with(ONE, Set.of()));
		assertTrue(Territory.EMPTY.of(ONE).isEmpty());
		assertFalse(Territory.EMPTY.claims(ONE, new RegionPos(0, 0)));
	}

	@Test
	void aClaimSurvivesTheSaveUnchanged() {
		Territory territory = Territory.EMPTY
				.with(ONE, TerritoryStamp.around(new RegionPos(0, 0), 3, extent(10)))
				.with(TWO, TerritoryStamp.around(new RegionPos(-4, 2), 3, extent(10)));

		Territory read = Territory.CODEC
				.parse(JsonOps.INSTANCE, Territory.CODEC.encodeStart(JsonOps.INSTANCE, territory)
						.getOrThrow())
				.getOrThrow();

		assertEquals(territory, read);
		assertEquals(territory.claimedRegions(), read.claimedRegions());
	}

	/** An unchanged claim has to encode to identical bytes, whatever order the set iterates in. */
	@Test
	void aClaimEncodesTheSameWayTwice() {
		Set<RegionPos> regions = TerritoryStamp.around(new RegionPos(1, 1), 2, extent(10));
		Territory one = Territory.EMPTY.with(ONE, regions);
		Territory other = Territory.EMPTY.with(ONE, new HashSet<>(regions));

		assertEquals(Territory.CODEC.encodeStart(JsonOps.INSTANCE, one).getOrThrow(),
				Territory.CODEC.encodeStart(JsonOps.INSTANCE, other).getOrThrow());
	}

	/** Two rows for one civilization would be a claim that disagreed with itself about its own size. */
	@Test
	void oneCivilizationCannotHoldTwoTerritories() {
		Territory.Holding holding = new Territory.Holding(ONE, Set.of(new RegionPos(0, 0)));

		assertThrows(IllegalArgumentException.class,
				() -> new Territory(List.of(holding, holding)));
	}

	/** A hand-edited save that lists a region twice is refused rather than silently deduplicated. */
	@Test
	void aSaveThatClaimsARegionTwiceIsRefused() {
		Territory territory = Territory.EMPTY.with(ONE, Set.of(new RegionPos(0, 0)));
		JsonElement encoded = Territory.CODEC.encodeStart(JsonOps.INSTANCE, territory).getOrThrow();

		JsonArray regions = encoded.getAsJsonObject().getAsJsonArray("holdings").get(0)
				.getAsJsonObject().getAsJsonArray("regions");
		regions.add(regions.get(0).deepCopy());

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
