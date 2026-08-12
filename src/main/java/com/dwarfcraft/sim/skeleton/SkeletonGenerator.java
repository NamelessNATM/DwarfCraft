package com.dwarfcraft.sim.skeleton;

import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.WorldSizing;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Builds the Skeleton. Runs exactly once per world, at creation, and never again (§S4).
 *
 * <p>A pure function of the world seed and the sizing the player chose. Every draw is taken inside a
 * pushed scope rooted on that seed (§S5.3), so generating the Skeleton consumes nothing from any
 * other stream, and each region draws from a stream addressed by its own coordinates — a later
 * change that takes an extra draw for one region cannot shift the outcome for its neighbours.
 *
 * <p><b>The radius is chosen, not drawn.</b> It used to be a seed-derived number between 4 and 8,
 * from before the sizing menu existed. That draw is gone rather than overridden: a random fallback
 * sitting behind a player's choice is how "why is my Large world small" reports get made, and a
 * generator with two sources for the same number will eventually disagree with the menu that
 * promised it. What the player set is the only thing that decides how far the world goes.
 *
 * <p>Density still draws, and has to: which frontier regions are civilized is a per-region coin
 * against {@link CivDensity#civilizedChance}, and a thinning frontier with no randomness in it would
 * be a disc with a hard edge. The dial sets the odds; the seed settles each region.
 */
public final class SkeletonGenerator {
	private static final String ROOT_TAG = "skeleton";

	private SkeletonGenerator() {
	}

	/**
	 * The Skeleton for {@code worldSeed} at {@code sizing}. Deterministic: same seed and same dials,
	 * same world, forever.
	 */
	public static Skeleton generate(long worldSeed, WorldSizing sizing) {
		Objects.requireNonNull(sizing, "sizing");

		try (RandomScope skeleton = RandomScope.root(worldSeed, ROOT_TAG)) {
			return new Skeleton(worldSeed, sizing.shape(), generateExtent(skeleton, sizing));
		}
	}

	private static CivilizedExtent generateExtent(RandomScope skeleton, WorldSizing sizing) {
		int radius = sizing.size().radiusRegions();
		CivDensity density = sizing.density();

		// Insertion order is fixed by the loop, and membership never depends on what was decided
		// for an earlier region — the set is built in a stable order purely so it is easy to read
		// in a debugger, not because anything downstream observes it.
		Set<RegionPos> civilized = new LinkedHashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				RegionPos region = new RegionPos(x, z);

				if (isCivilized(skeleton, region, radius, density)) {
					civilized.add(region);
				}
			}
		}

		return new CivilizedExtent(radius, civilized);
	}

	/**
	 * Civilization is dense at the heart and thins towards the frontier, at a rate the density dial
	 * sets. The origin region is always in — world spawn sits inside history at every density, so a
	 * new player is never dropped into an empty quarter of the map with nothing to find.
	 *
	 * <p>The curve itself lives on {@link CivDensity} rather than here, because
	 * {@code SizingEstimate} sums the same curve to tell the player how many regions they are about
	 * to get. Two copies of it would drift apart the first time either was tuned, and the symptom
	 * would be a menu that quietly lies.
	 */
	private static boolean isCivilized(RandomScope skeleton, RegionPos region, int radius,
			CivDensity density) {
		int distance = region.distanceTo(new RegionPos(0, 0));

		if (distance == 0) {
			return true;
		}

		try (RandomScope local = skeleton.push(region.toString())) {
			return local.random().nextFloat() < density.civilizedChance(distance, radius);
		}
	}
}
