package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import java.util.ArrayList;
import java.util.List;

/**
 * How the territory radius is derived from the two ladders (§S3.4).
 *
 * <p>DF's radius is 16 world tiles, hardcoded at all seventeen of its stamping call sites. It does
 * not port: a world tile is not a region, and sixteen regions would be a claim eight kilometres from
 * its seat in every direction. What ports is <b>how much of its world a founding civilization's
 * claim covers</b>, and where that lands here has to be measured against our own ladder of world
 * sizes — the AR15 pattern §S3.2.1a used for the civilization count.
 *
 * <h2>The quantity</h2>
 *
 * <p>One number, dimensionless in both worlds: a civilization's claim divided by the map area per
 * civilization. Equivalently, how many times over the world's civilizations claim their world
 * between them at year 1 — <b>above one means claims overlap</b>, which in DF they very freely do.
 *
 * <h2>The two ladders do not have the same shape, so the match is at one point</h2>
 *
 * <p>DF's five map sizes span 228x in tiles while its civilization count spans 8x, so its ratio runs
 * from about 19 on a pocket world — where five civilizations each claim four times the whole map —
 * down to 0.66 on a large one. Ours spans 27x in civilized regions against a count band of 3 to 9,
 * so it runs about 9x whatever radius is chosen. One radius therefore cannot match DF at both ends
 * of the menu, and pretending otherwise would be a curve fitted to a coincidence.
 *
 * <p><b>The judgement, stated because it is not a measurement:</b> the ladders are matched at their
 * middles. The middle rung of our sizing menu claims the same share of its world as the middle size
 * of DF's. Both middles are medians of their own ladder rather than a rung picked for the answer it
 * gives, and the interval the census admits is reported beside the number.
 */
public final class TerritoryRadiusDerivation {
	/**
	 * DF's five map sizes in world tiles: pocket, smaller, small, medium, large.
	 *
	 * <p>Only the last is confirmed by this project's own research — §S3.2.1's civilization-count
	 * formula divides by 66,049, which is 257 squared — and the rest are DF's published ladder of
	 * 17 / 33 / 65 / 129 / 257 tiles across.
	 */
	public static final int[] DF_MAP_TILES = {289, 1089, 4225, 16641, 66049};

	/** What DF's own count formula yields at those five sizes (§S3.2.1). */
	public static final int[] DF_CIVILIZATIONS = {5, 5, 10, 40, 40};

	/**
	 * The area of one DF stamp, in world tiles: radius 16 under the metric our own extent measures
	 * itself with ({@link com.dwarfcraft.sim.region.RegionPos#distanceTo}), which is a 33-by-33
	 * square centred on the site.
	 */
	public static final int DF_CLAIM_TILES = 33 * 33;

	/**
	 * Radii the derivation will consider. Bounded by the extent's own radius cap, because a claim
	 * reaching further than the civilized world does is the same claim as one reaching exactly that
	 * far — every region beyond it is clipped.
	 */
	public static final int MAX_RADIUS = CivilizedExtent.MAX_RADIUS_REGIONS;

	private TerritoryRadiusDerivation() {
	}

	/** How many regions a claim of {@code radius} covers before the extent clips it. */
	public static int claimRegions(int radius) {
		return (2 * radius + 1) * (2 * radius + 1);
	}

	/** DF's ratio at each of its five map sizes, smallest first. */
	public static double[] dfRatios() {
		double[] ratios = new double[DF_MAP_TILES.length];

		for (int i = 0; i < ratios.length; i++) {
			ratios[i] = DF_CLAIM_TILES / (DF_MAP_TILES[i] / (double) DF_CIVILIZATIONS[i]);
		}

		return ratios;
	}

	/** The middle of DF's ladder — its small world, where a claim is about 2.6 maps-per-civ. */
	public static double dfMiddleRatio() {
		double[] ratios = dfRatios();
		return ratios[ratios.length / 2];
	}

	/** The middle rung of our menu, by how much world each shape civilizes. */
	public static CivCensusRecord.Rung middleRung(CivCensusRecord census) {
		List<CivCensusRecord.Rung> ladder = new ArrayList<>(census.ladder());
		ladder.sort((left, right) ->
				Integer.compare(left.civilizedRegions(), right.civilizedRegions()));
		return ladder.get(ladder.size() / 2);
	}

	/**
	 * The same ratio at one of our rungs, before clipping: what its civilizations would claim
	 * between them at {@code radius}, over the world they have to claim it in.
	 *
	 * <p>Unclipped on purpose. The census reports what a founded world actually stamps, which is
	 * lower wherever a seat sits near the frontier — but a derivation that read the clipped number
	 * would make the shipped radius a function of which seeds the census happened to run, and the
	 * radius is not supposed to move when a seat does.
	 */
	public static double ratio(CivCensusRecord.Rung rung, int radius) {
		return rung.civilizations() * (double) claimRegions(radius) / rung.civilizedRegions();
	}

	/**
	 * The radius whose middle-rung ratio is closest to DF's middle, measured as a factor rather than
	 * a difference — the quantity spans two orders of magnitude across a ladder, so being 0.5 out at
	 * 2.5 and 0.5 out at 19 are not the same error.
	 */
	public static int pick(CivCensusRecord census) {
		CivCensusRecord.Rung middle = middleRung(census);
		double target = dfMiddleRatio();
		int best = 1;
		double bestDistance = Double.MAX_VALUE;

		for (int radius = 1; radius <= MAX_RADIUS; radius++) {
			double distance = Math.abs(Math.log(ratio(middle, radius) / target));

			if (distance < bestDistance) {
				bestDistance = distance;
				best = radius;
			}
		}

		return best;
	}

	/**
	 * How far out {@code radius} is at the middle rung, as a factor of DF's ratio. One is exact;
	 * the neighbours of the pick are what the interval the census admits is read off.
	 */
	public static double error(CivCensusRecord census, int radius) {
		return ratio(middleRung(census), radius) / dfMiddleRatio();
	}
}
