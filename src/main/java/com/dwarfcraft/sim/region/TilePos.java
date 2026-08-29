package com.dwarfcraft.sim.region;

/**
 * A tile's place in the world grid: the unit a region's area is counted in and the unit a
 * civilization is founded on (§59.1, §59.2).
 *
 * <h2>One grid, because DF has one grid</h2>
 *
 * <p><b>This is the same tile the region survey counts and the tile selector picks, and that is not
 * a convenience.</b> DF measures a region's size as a count of world tiles and then founds a
 * civilization on one of those tiles; the two are the same unit, so a region's score and the place
 * inside it are statements at one resolution. Defining the grid twice — a survey tile and a founding
 * tile, free to drift — would let a region be scored on ground the selector never looks at, and the
 * disagreement would be invisible from either side.
 *
 * <p>So the size lives here and {@link RegionSurveyor} reads it. {@link #SIZE_CHUNKS} is the dial
 * for both costs: the survey pays it once per civilized region at world creation, and the selector
 * pays it once per founding attempt inside one region. Cost moves as its square in both.
 *
 * <p>Coordinates are world-wide rather than region-local, which is what lets the selector's
 * neighbourhood sum read an apron of tiles past the region's own edge without a second coordinate
 * type: a tile knows {@link #region()} it belongs to, and the tile one step outside simply belongs
 * to the next one.
 */
public record TilePos(int x, int z) {
	/**
	 * A tile's edge in chunks. Two, so a tile is 32 blocks — fine enough to resolve where a mountain
	 * range stops, coarse enough that the noise column behind every sample is paid 256 times per
	 * region rather than 1,024.
	 */
	public static final int SIZE_CHUNKS = 2;

	/** A tile's edge in blocks. */
	public static final int SIZE_BLOCKS = SIZE_CHUNKS * 16;

	/** Tiles along one edge of a region. */
	public static final int PER_REGION_EDGE = RegionPos.SIZE_CHUNKS / SIZE_CHUNKS;

	/** Tiles in a region: the area of a region that is habitable everywhere. */
	public static final int PER_REGION = PER_REGION_EDGE * PER_REGION_EDGE;

	private static final int BLOCK_SHIFT = Integer.numberOfTrailingZeros(SIZE_BLOCKS);

	private static final int REGION_SHIFT = Integer.numberOfTrailingZeros(PER_REGION_EDGE);

	static {
		// Both conversions below are shifts, which produce a wrong tile rather than failing for a
		// size that does not divide. Catch a bad recalibration here rather than in a founding.
		if (Integer.bitCount(SIZE_CHUNKS) != 1 || Integer.bitCount(PER_REGION_EDGE) != 1) {
			throw new IllegalStateException("a tile of " + SIZE_CHUNKS + " chunks does not divide a "
					+ "region of " + RegionPos.SIZE_CHUNKS + " into a power-of-two grid");
		}
	}

	/** The tile containing the block column {@code (blockX, blockZ)}. */
	public static TilePos ofBlock(int blockX, int blockZ) {
		return new TilePos(blockX >> BLOCK_SHIFT, blockZ >> BLOCK_SHIFT);
	}

	/**
	 * The tile {@code localX} east and {@code localZ} south of {@code region}'s low corner.
	 *
	 * <p><b>Not bounds-checked, on purpose.</b> The selector's neighbourhood sum reads a one-tile
	 * apron outside the region it is scoring — a rim tile's 3×3 does not fit inside the region — so
	 * {@code -1} and {@link #PER_REGION_EDGE} are ordinary arguments here and name tiles in the
	 * neighbouring region. A candidate that must be inside the region is checked by the caller
	 * against {@link #region()}, which is a statement about the tile rather than about the arithmetic
	 * that produced it.
	 */
	public static TilePos in(RegionPos region, int localX, int localZ) {
		return new TilePos((region.x() << REGION_SHIFT) + localX, (region.z() << REGION_SHIFT) + localZ);
	}

	/** The region this tile belongs to. */
	public RegionPos region() {
		return new RegionPos(x >> REGION_SHIFT, z >> REGION_SHIFT);
	}

	/** Lowest block x inside this tile, inclusive. */
	public int minBlockX() {
		return x << BLOCK_SHIFT;
	}

	/** Lowest block z inside this tile, inclusive. */
	public int minBlockZ() {
		return z << BLOCK_SHIFT;
	}

	/**
	 * Block x of the tile centre.
	 *
	 * <p>The centre column and not the corner: a corner sample sits on the seam between two tiles,
	 * and on a region boundary it sits on the seam between two regions — one column would decide two
	 * regions' edges.
	 */
	public int centerBlockX() {
		return minBlockX() + SIZE_BLOCKS / 2;
	}

	/** Block z of the tile centre, for the reason {@link #centerBlockX()} gives. */
	public int centerBlockZ() {
		return minBlockZ() + SIZE_BLOCKS / 2;
	}

	/** The tile {@code dx} tiles east and {@code dz} tiles south of this one. */
	public TilePos offset(int dx, int dz) {
		return new TilePos(x + dx, z + dz);
	}

	/** Stable form used by logs, and readable beside {@link RegionPos#toString()}. */
	@Override
	public String toString() {
		return "tile:" + x + "," + z;
	}
}
