package com.dwarfcraft.sim.territory;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.region.RegionPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Where a claim borders on unclaimed ground (§S3.4).
 *
 * <h2>Derived, and there is no store</h2>
 *
 * <p>DF holds the frontier as its third territory store and re-tests it once a year, erasing tiles
 * that stopped being on an edge. <b>Neither the store nor the yearly pass is here, and the reason is
 * the same one:</b> DF maintains a frontier because its claims grow — seventeen stamp sites, a new
 * one every time a civilization founds a site — so the set changes under it and a full-map bitmap is
 * too expensive to re-derive on demand. Nothing in this build grows a claim. There is one stamp per
 * civilization, at founding, into an append-only record with no counterpart to its union
 * ({@link Territory}), so a yearly pass would re-derive a set that cannot have changed since the
 * last time it did, forever. That is the cost of the mechanism without the mechanism.
 *
 * <p>What is left is the question the frontier answers, and it is a walk over a few hundred
 * coordinates rather than a sweep of a bitmap: §S1.2's own rule is derive rather than store, and at
 * this size the store is the one thing DF needed that we do not.
 *
 * <p><b>What would build the store.</b> A pass that founds civ-owned sites (§S3.5's blocker), which
 * is what puts a second stamp on a living civilization and makes a claim grow. The maintenance
 * arrives with the growth it exists to service and not before — and that is the same event that
 * makes the influence index a store rather than a copy of the ownership one (§S3.4.3): both
 * absences are the single stamp, said twice.
 *
 * <h2>The edge is a claim's own</h2>
 *
 * <p>A frontier region is one this civilization claims with a neighbouring region it does not.
 * Two consequences, both intended:
 *
 * <ul>
 * <li><b>Uncivilized is unclaimed.</b> Nothing outside the Skeleton's extent is claimed by anybody
 *     and nothing ever will be, so a claim clipped by the edge of the civilized world is on the
 *     frontier along the whole clip. That is the honest reading: out there is ordinary Minecraft,
 *     which is as unclaimed as ground gets.
 * <li><b>A neighbour claimed by somebody else is still not yours.</b> Claims overlap freely and
 *     nothing resolves the overlap (§S3.4), so this asks about one claim at a time. A world-level
 *     frontier — claimed by anybody, bordering on claimed by nobody — would be a different question
 *     and would need a rule for whose edge it is; it is not asked yet and is not answered here.
 * </ul>
 *
 * <p>Neighbouring means the eight surrounding regions: distance 1 under {@link
 * RegionPos#distanceTo}, which is the metric the claim's own radius is measured in
 * ({@link TerritoryStamp#RADIUS_REGIONS}). A claim is a square under that metric, so its frontier is
 * the square's outer ring — and where the extent has thinned the claim into a blob, a region joined
 * to the rest only cornerwise is on the edge, because under this metric it has neighbours the claim
 * does not hold.
 */
public final class Frontier {
	private Frontier() {
	}

	/**
	 * Every region on the edge of what {@code civ} claims, in reading order (x then z).
	 *
	 * <p>Empty when the civilization claims nothing. It is never empty for a civilization that claims
	 * something: a finite claim always has an outermost region.
	 */
	public static List<RegionPos> of(Territory territory, CivId civ) {
		Objects.requireNonNull(territory, "territory");
		Objects.requireNonNull(civ, "civ");

		Set<RegionPos> claimed = territory.of(civ)
				.<Set<RegionPos>>map(Territory.Holding::regions)
				.orElse(Set.of());

		List<RegionPos> edge = new ArrayList<>();

		for (RegionPos region : claimed) {
			if (bordersUnclaimed(claimed, region)) {
				edge.add(region);
			}
		}

		edge.sort(Comparator.comparingInt(RegionPos::x).thenComparingInt(RegionPos::z));
		return List.copyOf(edge);
	}

	/**
	 * Whether {@code region} is on the edge of what {@code civ} claims.
	 *
	 * <p>False for a region the civilization does not claim, including one just outside it: the
	 * frontier is claimed ground bordering on unclaimed, not the unclaimed ground beyond it.
	 */
	public static boolean bounds(Territory territory, CivId civ, RegionPos region) {
		Objects.requireNonNull(territory, "territory");
		Objects.requireNonNull(civ, "civ");
		Objects.requireNonNull(region, "region");

		return territory.of(civ)
				.map(holding -> holding.claims(region) && bordersUnclaimed(holding.regions(), region))
				.orElse(false);
	}

	/** Whether any of the eight regions around {@code region} is outside {@code claimed}. */
	private static boolean bordersUnclaimed(Set<RegionPos> claimed, RegionPos region) {
		for (int x = region.x() - 1; x <= region.x() + 1; x++) {
			for (int z = region.z() - 1; z <= region.z() + 1; z++) {
				if ((x != region.x() || z != region.z()) && !claimed.contains(new RegionPos(x, z))) {
					return true;
				}
			}
		}

		return false;
	}
}
