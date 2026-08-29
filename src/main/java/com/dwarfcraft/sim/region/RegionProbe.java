package com.dwarfcraft.sim.region;

/**
 * The one question the region survey may ask the world: what is the ground like at this column
 * (§59.1)?
 *
 * <p><b>Deliberately one method, and deliberately not a terrain query.</b> A survey that could ask
 * the world open-ended questions would let region selection grow a term nobody wrote down, which is
 * the failure {@code SiteShaping} names — a scoring rule invented backwards from whatever the world
 * happened to be able to answer. This interface can say what a column is like and cannot say
 * anything else, so the survey's inputs are the ones {@link TerrainClass} lists and no others.
 *
 * <p><b>Pure, and expected to be expensive.</b> Implementations are called once per survey tile per
 * civilized region — {@link RegionSurvey#TILES_PER_REGION} times the extent — during world creation
 * and never during play. The real one runs a noise column per call, so callers do not call it twice
 * for the same column and do not call it at all outside a founding.
 */
@FunctionalInterface
public interface RegionProbe {
	/**
	 * What the ground is like at the block column {@code (blockX, blockZ)}.
	 *
	 * <p>Never null. A column the implementation cannot answer for is {@link TerrainClass#OCEAN} or
	 * {@link TerrainClass#PLAIN} as the implementation judges — never an absence, because a survey
	 * that could decline to answer would put an optional back into region selection, and F1.2
	 * established that a region is unattractive rather than ineligible.
	 */
	TerrainClass classify(int blockX, int blockZ);
}
