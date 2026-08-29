package com.dwarfcraft.sim.region;

/**
 * The two questions tile selection may ask the world, and the order of them is the point (§59.2,
 * §59.3).
 *
 * <h2>Two methods because there are two prices</h2>
 *
 * <p>DF's tile scan applies four hard rejects cheapest-first and the fourth is a different kind of
 * thing from the other three: it materialises the tile's {@code region_midmapst}, which is the one
 * tier below the world tile, and it is the only one that does any work. That ordering is a mechanic
 * — it is what keeps a scan over every tile of a region affordable — and a single-method probe would
 * hide it, because a caller could not tell which of its questions was the expensive one.
 *
 * <p>So the tiers are separate methods and their cost is stated here rather than discovered:
 *
 * <ul>
 * <li>{@link #surveyOf} is one height sample and a biome lookup. Paid for <b>every</b> tile of the
 *     region and its apron, in one bulk pass, because DF pre-scores its tiles before it scans them.
 * <li>{@link #buildable} is a grid of height samples inside one tile. Paid only for a candidate that
 *     has already passed the three cheap rejects, which is what bounds it to the number of times the
 *     running best actually improves.
 * </ul>
 *
 * <p><b>And nothing below that tier is askable.</b> §59.3's corrected finding is that founding needs
 * exactly one derivable tier below the world tile and nothing under it — no seed, no features, no
 * block. An interface that could answer a third kind of question is how a selector grows a term
 * nobody wrote down, which is the failure {@code SiteShaping} names.
 *
 * <p><b>Pure, and called only during a founding.</b> Both are asked at world creation while a
 * civilization is looking for somewhere to stand, and never during play.
 */
public interface TileProbe {
	/**
	 * What the ground at {@code tile} is like, and which biome it is.
	 *
	 * <p>Never null, for {@link RegionProbe}'s reason: a tile the implementation cannot answer for is
	 * water or ordinary country as it judges, never an absence. An optional here would make a tile
	 * unscoreable rather than unattractive, and F1.2 established that the founding has no such state.
	 */
	TileTerrain surveyOf(TilePos tile);

	/**
	 * Whether {@code tile} has ground a settlement could stand on: DF's fourth reject, and the only
	 * expensive one.
	 *
	 * <p>Asked last and asked rarely. An implementation is free to be slow here — the scan is built
	 * so that it is reached only by a candidate that already beats everything before it.
	 */
	boolean buildable(TilePos tile);
}
