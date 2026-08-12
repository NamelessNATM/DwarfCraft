package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.random.RandomScope;

/**
 * One cell of the harness world's region grid: an id, a seed, and whether it is loaded.
 *
 * <p>Both id and seed are derived from the world seed and the region's coordinates, so a region in
 * the harness is the same region the server would build from the same seed. Neither is stored, and
 * nothing here is allocated from a counter.
 *
 * <p>The loaded flag is the harness's model of the frozen-when-unloaded invariant. An unloaded
 * region receives no firings and accrues no backdated state; loading it again does not replay
 * anything.
 */
public final class HeadlessRegion {
	private final int x;
	private final int z;
	private final RegionId id;
	private final long seed;

	private boolean loaded = true;

	HeadlessRegion(long worldSeed, int x, int z, long seed) {
		this.x = x;
		this.z = z;
		this.id = RegionId.of(worldSeed, x, z);
		this.seed = seed;
	}

	public int x() {
		return x;
	}

	public int z() {
		return z;
	}

	public RegionId id() {
		return id;
	}

	/** This region's simulation seed, derived from the world seed and its position. */
	public long seed() {
		return seed;
	}

	public boolean isLoaded() {
		return loaded;
	}

	/**
	 * Opens this region's root random stream, rooted at its own seed so draws here cannot perturb
	 * any other region's stream. Push a tag for each thing being generated and close in order.
	 */
	public RandomScope openScope() {
		return RandomScope.root(seed, tag());
	}

	/** The provenance tag naming this region, e.g. {@code region:3,-2}. */
	public String tag() {
		return "region:" + x + "," + z;
	}

	void setLoaded(boolean loaded) {
		this.loaded = loaded;
	}

	@Override
	public String toString() {
		return tag() + (loaded ? "" : " (unloaded)");
	}
}
