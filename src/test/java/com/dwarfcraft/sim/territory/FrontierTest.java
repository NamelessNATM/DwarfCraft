package com.dwarfcraft.sim.territory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * T3.4: the frontier, derived (§S3.4.4).
 *
 * <p>The task's test — a region that stops being on an edge leaves the frontier, and the store never
 * shrinks — is {@link #aRegionThatStopsBeingOnAnEdgeLeavesTheFrontierWithNothingErased()}. It passes
 * without an erase step existing anywhere, which is the finding: the frontier follows the claim
 * because it is a function of it, and there is nothing to maintain.
 */
class FrontierTest {
	private static final long SEED = 0x3C1F_0004L;

	private static final CivId ONE = CivId.of(SEED, 0);

	private static final CivId TWO = CivId.of(SEED, 1);

	/** A claim is a square, so its frontier is the square's outer ring and its interior is not on it. */
	@Test
	void theFrontierIsTheOuterRingOfAClaim() {
		Territory territory = Territory.EMPTY
				.with(ONE, reaching(TerritoryStamp.disc(new RegionPos(0, 0), 2, extent(10))));

		List<RegionPos> edge = Frontier.of(territory, ONE);

		assertEquals(16, edge.size(), "a 5 by 5 claim has 25 regions and 9 of them are interior");
		assertTrue(edge.contains(new RegionPos(2, 0)), "the side of the square is not on the edge");
		assertTrue(edge.contains(new RegionPos(-2, 2)), "the corner of the square is not on the edge");
		assertFalse(edge.contains(new RegionPos(0, 0)), "the seat of a radius-2 claim is on the edge");
		assertFalse(edge.contains(new RegionPos(1, 1)), "an interior region is on the edge");
	}

	/** Claiming one region is claiming an edge and nothing else. */
	@Test
	void aClaimOfOneRegionIsEntirelyFrontier() {
		Territory territory = Territory.EMPTY.with(ONE, reaching(Set.of(new RegionPos(4, -1))));

		assertEquals(List.of(new RegionPos(4, -1)), Frontier.of(territory, ONE));
	}

	/** A civilization that claims nothing borders on nothing. Not an error and not a store lookup. */
	@Test
	void aCivilizationThatClaimsNothingHasNoFrontier() {
		assertEquals(List.of(), Frontier.of(Territory.EMPTY, ONE));
		assertFalse(Frontier.bounds(Territory.EMPTY, ONE, new RegionPos(0, 0)));
	}

	/**
	 * The task's test, and the finding under it. A region interior to nothing becomes interior when
	 * the claim around it fills in — and it leaves the frontier with no erase step run, because the
	 * frontier is derived. The store only grows across the same change: it has no method that could
	 * do otherwise (§S3.4).
	 */
	@Test
	void aRegionThatStopsBeingOnAnEdgeLeavesTheFrontierWithNothingErased() {
		CivilizedExtent extent = extent(10);
		RegionPos seat = new RegionPos(0, 0);

		Territory before = Territory.EMPTY.with(ONE, reaching(TerritoryStamp.disc(seat, 0, extent)));
		int claimedBefore = before.of(ONE).orElseThrow().influence().size();

		assertTrue(Frontier.bounds(before, ONE, seat),
				"a civilization claiming one region claims an edge and nothing else");

		// The only way a claim changes: another stamp, unioned in. There is no counterpart to it.
		Territory after = before.with(ONE, reaching(TerritoryStamp.disc(seat, 1, extent)));

		assertFalse(Frontier.bounds(after, ONE, seat),
				"the seat is surrounded on all eight sides and is still called frontier");
		assertFalse(Frontier.of(after, ONE).contains(seat), "the frontier disagrees with itself");

		assertTrue(after.of(ONE).orElseThrow().influence().size() > claimedBefore,
				"the claim did not grow, so this proves nothing");
		assertTrue(after.of(ONE).orElseThrow().influence().containsAll(before.of(ONE).orElseThrow().influence()),
				"the append-only store lost a region while the frontier was changing");
	}

	/**
	 * Uncivilized is unclaimed (§S3.4.4). A claim clipped by the edge of the civilized world is on the
	 * frontier along the clip: out there is ordinary Minecraft, which nobody claims and nobody will.
	 */
	@Test
	void aClaimClippedByTheEdgeOfTheCivilizedWorldIsFrontierAlongTheClip() {
		CivilizedExtent extent = extent(2);
		Territory territory = Territory.EMPTY
				.with(ONE, reaching(TerritoryStamp.disc(new RegionPos(0, 0), 4, extent)));

		assertEquals(extent.size(), territory.of(ONE).orElseThrow().influence().size(),
				"the whole civilized world should be claimed");
		assertTrue(Frontier.bounds(territory, ONE, new RegionPos(2, 2)),
				"a region on the edge of the civilized world is not on the frontier");
		assertFalse(Frontier.bounds(territory, ONE, new RegionPos(0, 0)),
				"a region surrounded by claimed regions is on the frontier");
		assertEquals(extent.size() - 9, Frontier.of(territory, ONE).size(),
				"a claim covering a 5 by 5 world has a 3 by 3 interior");
	}

	/**
	 * The frontier is a claim's own edge. A neighbour claimed by somebody else is ground you do not
	 * hold, and claims overlap with nothing resolving it — so one region is interior to one claim and
	 * frontier to another, and both readings are correct.
	 */
	@Test
	void aNeighbourClaimedBySomebodyElseIsStillNotYours() {
		CivilizedExtent extent = extent(10);
		Territory territory = Territory.EMPTY
				.with(ONE, reaching(TerritoryStamp.disc(new RegionPos(0, 0), 1, extent)))
				.with(TWO, reaching(TerritoryStamp.disc(new RegionPos(2, 0), 3, extent)));

		RegionPos shared = new RegionPos(1, 0);

		assertEquals(List.of(ONE, TWO), territory.influencers(shared),
				"the fixture is not the overlap case");
		assertTrue(Frontier.bounds(territory, ONE, shared),
				"the second civilization's claim filled in the first one's edge");
		assertFalse(Frontier.bounds(territory, TWO, shared),
				"a region interior to its own claim was called frontier because another claim ends there");
	}

	/**
	 * Neighbouring is the metric the claim's own radius is measured in — all eight around, not the
	 * four orthogonal — so a region whose only unclaimed neighbour is diagonal is on the edge. The
	 * case is reachable: the extent is a thinned blob and clips claims into shapes with such holes.
	 */
	@Test
	void aDiagonalGapIsAnEdge() {
		Set<RegionPos> claimed = new HashSet<>(TerritoryStamp.disc(new RegionPos(0, 0), 1, extent(10)));
		claimed.remove(new RegionPos(1, 1));

		Territory territory = Territory.EMPTY.with(ONE, reaching(claimed));

		assertTrue(Frontier.bounds(territory, ONE, new RegionPos(0, 0)),
				"the four regions orthogonally around the seat are claimed and the corner is not, "
						+ "which is an edge under the metric the radius uses");
	}

	/** Unclaimed ground next to a claim is not the frontier — the frontier is the claimed side of it. */
	@Test
	void theUnclaimedSideOfTheEdgeIsNotTheFrontier() {
		Territory territory = Territory.EMPTY
				.with(ONE, reaching(TerritoryStamp.disc(new RegionPos(0, 0), 1, extent(10))));

		assertFalse(Frontier.bounds(territory, ONE, new RegionPos(2, 0)));
		assertFalse(Frontier.of(territory, ONE).contains(new RegionPos(2, 0)));
	}

	/** Reading order, so a readout lists the edge the same way twice. */
	@Test
	void theFrontierIsOrdered() {
		Territory territory = Territory.EMPTY
				.with(ONE, reaching(TerritoryStamp.disc(new RegionPos(0, 0), 1, extent(10))));

		assertEquals(List.of(
				new RegionPos(-1, -1), new RegionPos(-1, 0), new RegionPos(-1, 1),
				new RegionPos(0, -1), new RegionPos(0, 1),
				new RegionPos(1, -1), new RegionPos(1, 0), new RegionPos(1, 1)),
				Frontier.of(territory, ONE),
				"the ring of a 3 by 3 claim, in reading order, and its middle is not on it");
	}

	/**
	 * A claim that reaches these regions and holds none of them.
	 *
	 * <p>The frontier is asked of the influence disc (see {@link Frontier}), so what a fixture has to
	 * state is reach. Holding nothing is not a special case being dodged: a site's own region is
	 * inside its disc, so a held region is always a reached one and the edge is the same either way.
	 */
	private static TerritoryStamp.Stamp reaching(Set<RegionPos> regions) {
		return new TerritoryStamp.Stamp(Set.of(), regions);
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
