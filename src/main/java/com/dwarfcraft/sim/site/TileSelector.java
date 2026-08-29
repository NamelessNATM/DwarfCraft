package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.TilePos;
import com.dwarfcraft.sim.region.TileProbe;
import com.dwarfcraft.sim.region.TileTerrain;

import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Where inside a chosen region a civilization actually stands: DF's tile scan, pre-scored by
 * neighbourhood and rejected cheapest-first (§59.2).
 *
 * <h2>The scan, whole</h2>
 *
 * <pre>
 * base[tile]  = biome_support[biome]           // a weight, and zero for a biome nobody weighted
 * base[tile]  = 0                              // if the tile is savage
 * score[tile] = sum of base over the 3×3 around it
 *
 * for each tile of the region, in order:
 *     reject if the tile already holds a site           // a set lookup
 *     reject if start_biome does not name its biome     // the founder's filter
 *     reject if its score does not beat the running best
 *     reject if the ground will not carry a settlement  // the expensive tier
 *     otherwise it is the new best
 * </pre>
 *
 * <h2>The pre-score is a bulk pass and the rejects are a scan, which is what "cheapest first" means</h2>
 *
 * <p>DF pre-scores every tile and then applies four hard rejects per candidate, and the two halves
 * have different costs for different reasons. The pre-score is one cheap probe read per tile of the
 * region <em>and its apron</em>, paid unconditionally; the rejects are per candidate and are ordered
 * so that the only one that touches the world — {@link TileProbe#buildable}, DF's
 * {@code FUN_01ef9380} materialising the tile's mid-map — is reached only by a candidate that has
 * already survived a set lookup, a filter test and an integer compare.
 *
 * <p><b>That ordering is the mechanic and it is observable rather than asserted.</b> A tile rejected
 * for holding a site costs nothing at all beyond the bulk pass; a tile rejected by the founder's
 * biome list costs nothing more than that; only an improvement pays for terrain. The bound on the
 * expensive tier is therefore the number of times the running best improves, not the number of
 * tiles.
 *
 * <h2>The neighbourhood sum, and the apron it needs</h2>
 *
 * <p><b>A tile is worth what is around it, not what is on it.</b> DF sums the 3×3, so the best place
 * to found is the middle of good country rather than the single best square in a bad neighbourhood —
 * which is what stops a civilization being seated on the one meadow in a desert. A rim tile's 3×3
 * does not fit inside the region, so a one-tile apron outside it is read for its weight only, the
 * same trick and the same reason as {@code RegionSurveyor}'s: without it the region's own edge would
 * score two thirds of the interior for being an edge, and every civilization would be pushed to the
 * middle of its region by an artefact of where we drew the grid.
 *
 * <p><b>The apron is weighed and never chosen.</b> Only tiles inside the region are candidates: the
 * region is what region selection picked, and a founding that wandered a tile outside it would be
 * standing somewhere the score above it never scored.
 *
 * <h2>The filter and the weight are read here, and they are read differently</h2>
 *
 * <p>This is the reader both tables were authored for in F1.4 and it is where DF's adjacency trap
 * would bite. {@link BiomeSupport} is consulted for <b>every</b> tile in the neighbourhood, including
 * ones the founder could not itself stand on — a people is pulled toward country it likes even where
 * the tile it would take is only next to it. {@link SiteShaping#canFoundIn} is consulted for the
 * <b>candidate alone</b>, and it is absolute: an unnamed biome is refused however high the score
 * around it. A weight read as a filter founds nothing and a filter read as a weight founds
 * everywhere, and here the two are not merely used differently, they are different types.
 *
 * <h2>What is not in the score, and why none of it is invented here</h2>
 *
 * <p>DF adjusts the base term by river size, temperature, salinity, evilness bands and world size,
 * and then adds {@code +40 − finder_rank}. <b>None of that is reproduced and none of it is faked.</b>
 * The bands have no per-tile producer in this tree — the same reason savagery is a bit rather than
 * DF's 0–100 band — and {@code finder_rank} and the world-size term are the authoring bill's
 * outstanding half (§59, authoring bill). A term invented to fill one of those slots would be a
 * scoring rule derived backwards from whatever the world happened to be able to answer, which is
 * exactly what {@link SiteShaping} warns this class against.
 *
 * <h2>Ties, order, and the draw this does not take</h2>
 *
 * <p>DF's third reject is "score below the running best". <b>Ours also rejects an equal score</b>,
 * which makes the tie-break first-in-scan-order rather than last, and both are deterministic. The
 * reason is cost: a region of uniform ground is entirely ties, and keeping them would run the
 * expensive reject once per tile instead of once per region.
 *
 * <p><b>No random number is drawn here.</b> The seat is the one step of a founding that consumes
 * one (§59.1), and adding a second draw inside the tile scan would put a terrain-shaped prefix in
 * front of everything a civilization draws afterwards — its name, its ruler, its values. DF jitters
 * its selector's sampling and stabilises it for realisation; ours does not sample jittered at all,
 * so there is nothing here to stabilise later.
 *
 * <h2>{@code has_site}, at last at the granularity it belongs to</h2>
 *
 * <p>DF's one hard spacing rule is a bit on a tile, and §59.1 refused to apply it to regions because
 * doing so would deal each region to one civilization and rebuild the exclusive seat pool F1.2
 * deleted. Here it is a tile rule against tiles: two civilizations seated in one crowded region take
 * two different tiles of it, and a region does not run out until its ground does.
 *
 * <p><b>The set belongs to the attempt, like the link book.</b> A rejected founding attempt drops
 * this object whole, so nothing it marked survives it. It is not read back out of the site store,
 * and cannot be: a stored site records the region it stands in and not the tile, which is the state
 * of the save format rather than of this scan — see {@link FoundingTile}.
 */
public final class TileSelector {
	/** How far a tile's score reaches: DF's 3×3, stated as its radius. */
	public static final int NEIGHBOURHOOD_RADIUS = 1;

	private final TileProbe probe;

	/** DF's {@code region_map_entry.flags} bit 3, for the tiles this attempt has founded on. */
	private final Set<TilePos> occupied = new HashSet<>();

	private TileSelector(TileProbe probe) {
		this.probe = probe;
	}

	/** A selector that reads {@code probe} and starts with every tile in the world unfounded. */
	public static TileSelector over(TileProbe probe) {
		return new TileSelector(Objects.requireNonNull(probe, "probe"));
	}

	/**
	 * The best tile of {@code region} a civilization shaped by {@code shaping} may found on, or
	 * nothing if the region has none.
	 *
	 * <p><b>Empty is the producer §59.15 was waiting for.</b> Region selection cannot fail — a region
	 * is unattractive or crowded, never ineligible — so the only thing that can refuse a seat is this
	 * scan, and a refusal here is what makes the caller erase the region and try somewhere else. A
	 * people that founds only in mountains, seated in a region whose score came from its area, walks
	 * out of it and the next pass scores a strictly smaller world.
	 *
	 * <p>Marks the chosen tile as holding a site, which is where DF's mint sets the flag. The
	 * founding that follows cannot fail in a way that would need it cleared — the allocator returns a
	 * site or throws — and a whole rejected attempt drops this object anyway.
	 */
	public Optional<FoundingTile> choose(RegionPos region, SiteShaping shaping) {
		Objects.requireNonNull(region, "region");
		Objects.requireNonNull(shaping, "shaping");

		int span = TilePos.PER_REGION_EDGE + 2 * NEIGHBOURHOOD_RADIUS;
		TileTerrain[][] terrain = new TileTerrain[span][span];
		int[][] base = new int[span][span];

		// The bulk pass: every tile of the region and the apron around it, weighed once. Indexed with
		// the apron included, so the region's own tiles run 1..PER_REGION_EDGE on each axis.
		for (int gx = 0; gx < span; gx++) {
			for (int gz = 0; gz < span; gz++) {
				TilePos tile = TilePos.in(region, gx - NEIGHBOURHOOD_RADIUS, gz - NEIGHBOURHOOD_RADIUS);
				TileTerrain ground = probe.surveyOf(tile);

				if (ground == null) {
					throw new IllegalStateException("the tile probe declined to describe " + tile
							+ "; a tile nothing can be said about would be unscoreable rather than "
							+ "unattractive, and the founding has no such state");
				}

				terrain[gx][gz] = ground;

				// DF's savagery cutoff zeroes the base term outright rather than weighting it down,
				// so savage ground is worth nothing to anybody however much they like the biome.
				base[gx][gz] = ground.savage() ? 0 : shaping.support().weight(ground.biome());
			}
		}

		FoundingTile best = null;
		int bestScore = Integer.MIN_VALUE;

		for (int gx = NEIGHBOURHOOD_RADIUS; gx < span - NEIGHBOURHOOD_RADIUS; gx++) {
			for (int gz = NEIGHBOURHOOD_RADIUS; gz < span - NEIGHBOURHOOD_RADIUS; gz++) {
				TilePos tile = TilePos.in(region, gx - NEIGHBOURHOOD_RADIUS, gz - NEIGHBOURHOOD_RADIUS);

				// 1. has_site. A set lookup, and the only reject that reads neither the world nor the
				// founder.
				if (occupied.contains(tile)) {
					continue;
				}

				// 2. start_biome. The founder's own filter, off ground already in hand.
				if (!shaping.canFoundIn(terrain[gx][gz].biome())) {
					continue;
				}

				// 3. The running best, over the neighbourhood sum.
				int score = neighbourhood(base, gx, gz);

				if (score <= bestScore) {
					continue;
				}

				// 4. The expensive tier, and the only reject that costs anything per candidate.
				if (!probe.buildable(tile)) {
					continue;
				}

				bestScore = score;
				best = new FoundingTile(tile, terrain[gx][gz].mountainous());
			}
		}

		if (best != null) {
			occupied.add(best.position());
		}

		return Optional.ofNullable(best);
	}

	/** Whether this attempt has already founded on {@code tile}. DF's {@code has_site} bit. */
	public boolean holdsSite(TilePos tile) {
		return occupied.contains(Objects.requireNonNull(tile, "tile"));
	}

	/** How many tiles this attempt has founded on. */
	public int sites() {
		return occupied.size();
	}

	/**
	 * What {@code (gx, gz)} is worth with its neighbours: DF's 3×3 sum over the pre-scored grid.
	 *
	 * <p>Reads the apron freely, which is the whole reason the grid carries one.
	 */
	private static int neighbourhood(int[][] base, int gx, int gz) {
		int score = 0;

		for (int dx = -NEIGHBOURHOOD_RADIUS; dx <= NEIGHBOURHOOD_RADIUS; dx++) {
			for (int dz = -NEIGHBOURHOOD_RADIUS; dz <= NEIGHBOURHOOD_RADIUS; dz++) {
				score += base[gx + dx][gz + dz];
			}
		}

		return score;
	}

	@Override
	public String toString() {
		return "TileSelector[" + occupied.size() + " tiles founded on]";
	}
}
