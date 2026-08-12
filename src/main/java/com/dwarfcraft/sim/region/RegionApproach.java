package com.dwarfcraft.sim.region;

import java.util.ArrayList;
import java.util.List;

/**
 * Which regions a viewer has approached (§S4.2). Pure geometry: a position in, region positions out.
 *
 * <p><b>Approach, not arrival.</b> A viewer approaches the region they are standing in and any
 * neighbour whose border is within {@link #MARGIN_BLOCKS} of them. History for the ground someone
 * is walking toward therefore starts being built before they get there, which is what lets the
 * heavy layer run a beat behind vanilla's terrain streaming without the player ever waiting on it.
 *
 * <p><b>And not chunk load.</b> Nothing here knows what a chunk is. A region is approached because
 * somebody is near it, so the trigger fires once per region per approach — where a chunk-load hook
 * would fire hundreds of times inside one region and, worse, would fire for chunks loaded for
 * reasons that are not a player at all: a portal, a spawn chunk, a forced chunk, a teleport landing
 * pad. Figure count and generation cost would then track chunk churn rather than where people
 * actually go (§S4.2, and the same argument §S3.3 makes about traffic).
 *
 * <p>The margin is a starting figure, not a measured one, exactly like the region size it is
 * relative to (§S4.6). It is deliberately smaller than half a region, which is what bounds the
 * answer: a viewer can be near at most one border per axis, so at most four regions come back and
 * a corner is the worst case.
 */
public final class RegionApproach {
	/**
	 * How near a border a viewer must be for the region across it to count as approached. Eight
	 * chunks — about a default render distance, so history for what someone can see is already
	 * being built by the time they can see it.
	 */
	public static final int MARGIN_BLOCKS = 128;

	static {
		// The bound above is only true while a region is wider than two margins; a recalibration
		// that broke it would silently start returning nine regions per viewer.
		if (MARGIN_BLOCKS * 2 >= RegionPos.SIZE_BLOCKS) {
			throw new IllegalStateException("approach margin " + MARGIN_BLOCKS + " does not fit twice "
					+ "inside a " + RegionPos.SIZE_BLOCKS + "-block region");
		}
	}

	/** The most regions one viewer can approach at once: their own, plus a corner's two neighbours. */
	public static final int MAX_PER_VIEWER = 4;

	private RegionApproach() {
	}

	/**
	 * The regions a viewer at {@code (blockX, blockZ)} has approached, their own region first and
	 * the rest in a fixed order. Never empty, never longer than {@link #MAX_PER_VIEWER}.
	 *
	 * <p>Y is not a parameter: regions are columns (§S4), so a viewer at bedrock and one in the
	 * clouds above them approach the same history.
	 */
	public static List<RegionPos> from(int blockX, int blockZ) {
		RegionPos home = RegionPos.ofBlock(blockX, blockZ);
		List<RegionPos> approached = new ArrayList<>(MAX_PER_VIEWER);
		approached.add(home);

		int westward = blockX - home.minBlockX() < MARGIN_BLOCKS ? -1 : 0;
		int eastward = home.maxBlockX() - blockX < MARGIN_BLOCKS ? 1 : 0;
		int northward = blockZ - home.minBlockZ() < MARGIN_BLOCKS ? -1 : 0;
		int southward = home.maxBlockZ() - blockZ < MARGIN_BLOCKS ? 1 : 0;

		// At most one of each pair is non-zero, so this adds at most three neighbours: the region
		// across each near border, and the one diagonally through the corner where both are near.
		int nearX = westward != 0 ? westward : eastward;
		int nearZ = northward != 0 ? northward : southward;

		if (nearX != 0) {
			approached.add(home.offset(nearX, 0));
		}

		if (nearZ != 0) {
			approached.add(home.offset(0, nearZ));
		}

		if (nearX != 0 && nearZ != 0) {
			approached.add(home.offset(nearX, nearZ));
		}

		return approached;
	}
}
