package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.territory.TerritoryStamp;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * How far out a region has to look before it can say what is true of it (§S4.1, §59.11 D13).
 *
 * <p>A region generated on demand is not self-contained. Its claim state is stamped by sites that
 * stand somewhere else — up to {@link #LOAD_DISTANCE_REGIONS} away — so a generator that read only
 * the region it was building would produce ground that nobody influences and would be wrong without
 * anything reporting it. This is the neighbourhood it must see instead.
 *
 * <p><b>The distance is the influence radius, and it is defined as that constant rather than beside
 * it.</b> §59.11's finding is that a hardcoded stamp radius <em>is</em> an architectural constraint
 * on loading: whatever distance influence reaches, generation has to reach the same distance to
 * observe it. Two numbers agreeing today is not the same property as one number — the defect the
 * entry names is a radius appearing in two places, where raising one leaves regions silently missing
 * the claims that reach into them.
 *
 * <p><b>A minimum, not a policy.</b> How many regions are held resident is
 * {@link RegionCache#DEFAULT_CAPACITY}'s business and is decided by memory; how far a region has to
 * look to be correct is decided here, and nothing may set the first below what the second needs to
 * read.
 */
public final class RegionNeighbourhood {
	/**
	 * How far, in regions, a region's own state can be reached into from outside it. The influence
	 * radius by definition — see the class note for why this is not its own number.
	 */
	public static final int LOAD_DISTANCE_REGIONS = TerritoryStamp.RADIUS_REGIONS;

	private RegionNeighbourhood() {
	}

	/**
	 * Every region whose sites can reach {@code region}, in reading order (x then z), including
	 * {@code region} itself.
	 *
	 * <p>Unclipped: this is geometry and not a world. A caller with an extent in hand intersects it,
	 * which is what makes the neighbourhood answerable before the Skeleton is loaded.
	 */
	public static Set<RegionPos> around(RegionPos region) {
		Objects.requireNonNull(region, "region");
		Set<RegionPos> neighbourhood = new LinkedHashSet<>();

		for (int x = region.x() - LOAD_DISTANCE_REGIONS; x <= region.x() + LOAD_DISTANCE_REGIONS; x++) {
			for (int z = region.z() - LOAD_DISTANCE_REGIONS; z <= region.z() + LOAD_DISTANCE_REGIONS;
					z++) {
				neighbourhood.add(new RegionPos(x, z));
			}
		}

		return neighbourhood;
	}

	/** Whether a site standing in {@code site} can reach {@code region}. */
	public static boolean reaches(RegionPos site, RegionPos region) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(region, "region");

		return site.distanceTo(region) <= LOAD_DISTANCE_REGIONS;
	}
}
