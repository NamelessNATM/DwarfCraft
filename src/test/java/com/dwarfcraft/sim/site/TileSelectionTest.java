package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.region.RegionAlignment;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurveyor;
import com.dwarfcraft.sim.region.TerrainClass;
import com.dwarfcraft.sim.region.TilePos;
import com.dwarfcraft.sim.region.TileProbe;
import com.dwarfcraft.sim.region.TileTerrain;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * F2.3's scan: what a region's tiles are worth, which of them are refused and in what order, and
 * which one a civilization ends up standing on (§59.2).
 *
 * <p><b>No world, no generator, no registry</b> — every test drives {@link TileProbe} with a stated
 * world, which is the whole reason it is an interface. The Minecraft half is a height sample and a
 * biome lookup with nothing to get wrong; the half worth testing is the arithmetic and the order of
 * the rejects.
 *
 * <p>The two things this file is most careful about are the two that are silent when wrong. A
 * neighbourhood sum read as a per-tile score founds civilizations on isolated squares, and it looks
 * fine. A filter read as a weight founds everywhere and a weight read as a filter founds nowhere,
 * and DF lays the two arrays side by side.
 */
class TileSelectionTest {
	private static final RegionPos REGION = new RegionPos(2, -3);

	private static final Identifier LOVED = Identifier.withDefaultNamespace("stony_peaks");

	private static final Identifier LIKED = Identifier.withDefaultNamespace("meadow");

	/** Country the founder may not found in, however much it is worth to it. */
	private static final Identifier FORBIDDEN = Identifier.withDefaultNamespace("desert");

	/** Country the founder may found in and nothing weighs: the background of a stated world. */
	private static final Identifier BARE = Identifier.withDefaultNamespace("plains");

	private static final int EDGE = TilePos.PER_REGION_EDGE;

	/**
	 * The grid the selector picks on is the grid the survey counts on. Two definitions of it could
	 * drift, and a region would then be scored on ground the selector never looks at.
	 */
	@Test
	void theSurveyAndTheSelectorCountTheSameTile() {
		assertEquals(RegionSurveyor.TILES_PER_REGION, TilePos.PER_REGION);
		assertEquals(RegionSurveyor.TILE_BLOCKS, TilePos.SIZE_BLOCKS);
		assertEquals(REGION, TilePos.in(REGION, EDGE - 1, 0).region());
		assertEquals(REGION.offset(1, 0), TilePos.in(REGION, EDGE, 0).region(),
				"a tile one past the region's edge belongs to the next region, which is what makes "
						+ "the apron ordinary coordinates rather than a special case");
	}

	/**
	 * <b>The sum is the mechanic.</b> A tile is worth what is around it, so the best square in a bad
	 * neighbourhood loses to the middle of a broad mediocre one — which is what stops a civilization
	 * being founded on the single meadow in a desert.
	 *
	 * <p>The numbers are chosen so the two readings cannot be confused: as a per-tile score the lone
	 * tile wins at 100 against 20; as a 3×3 sum it loses at 100 against 180.
	 */
	@Test
	void aTileIsWorthWhatIsAroundItAndNotWhatIsOnIt() {
		TilePos lone = TilePos.in(REGION, 2, 2);
		TilePos middle = TilePos.in(REGION, 10, 10);
		Set<TilePos> patch = square(middle, 1);

		Ground ground = new Ground(tile -> lone.equals(tile) ? LOVED
				: patch.contains(tile) ? LIKED : BARE);

		SiteShaping shaping = shaping(Map.of(LOVED, 100, LIKED, 20),
				List.of(LOVED, LIKED, BARE));

		FoundingTile chosen = TileSelector.over(ground).choose(REGION, shaping).orElseThrow();

		assertTrue(patch.contains(chosen.position()),
				"the founding went to " + chosen.position() + ", the single best tile in the region; "
						+ "the score is being read per tile rather than summed over the 3×3");
		assertEquals(middle, chosen.position(),
				"the founding did not land on the centre of the best neighbourhood");
	}

	/**
	 * The apron: a tile at the region's own rim is worth what is over the boundary too. Without it the
	 * edge of every region would score two thirds of its interior for being an edge, and every
	 * civilization in the world would be pushed toward the middle of its region by where we drew the
	 * grid.
	 *
	 * <p>And the apron is <b>weighed and never chosen</b>: the good country here is entirely outside
	 * the region, and the founding stands on the region's own rim looking at it.
	 */
	@Test
	void groundOutsideTheRegionIsWeighedAndNeverStoodOn() {
		Ground ground = new Ground(tile -> tile.region().equals(REGION) ? LIKED : LOVED);
		SiteShaping shaping = shaping(Map.of(LOVED, 100, LIKED, 1), List.of(LIKED));

		FoundingTile chosen = TileSelector.over(ground).choose(REGION, shaping).orElseThrow();

		assertEquals(REGION, chosen.position().region(),
				"the founding stood on " + chosen.position() + ", which is outside the region region "
						+ "selection chose; the apron is a weight and not a candidate");
		assertTrue(onTheRim(chosen.position()),
				"the founding ignored the country over the boundary; a rim tile's 3×3 reaches past "
						+ "the region and here that is where all the weight is");
	}

	/**
	 * DF subtracts savagery rather than discounting it, and at this tier it zeroes the base term
	 * outright: savage ground is worth nothing to anybody, however much they like the biome standing
	 * on it.
	 */
	@Test
	void savageGroundIsWorthNothingHoweverWellItIsLiked() {
		TilePos wild = TilePos.in(REGION, 4, 4);
		TilePos quiet = TilePos.in(REGION, 12, 12);

		Ground ground = new Ground(
				tile -> square(wild, 1).contains(tile) || square(quiet, 1).contains(tile)
						? LOVED : LIKED,
				tile -> square(wild, 1).contains(tile));

		SiteShaping shaping = shaping(Map.of(LOVED, 100, LIKED, 0), List.of(LOVED, LIKED));

		FoundingTile chosen = TileSelector.over(ground).choose(REGION, shaping).orElseThrow();

		assertEquals(quiet, chosen.position(),
				"the founding went to the savage patch, which is worth as much as the quiet one only "
						+ "if savagery is being weighted instead of subtracted");
	}

	/**
	 * <b>DF's adjacency trap, closed.</b> {@code biome_support} is a weight and {@code start_biome} is
	 * a filter, and here the same biome is the most valuable ground in the region and refused: the
	 * founding goes to worthless country the founder named instead.
	 */
	@Test
	void theFoundingListRefusesGroundTheSupportTableLoves() {
		Ground ground = new Ground(tile -> tileIndex(tile, REGION) < EDGE * EDGE / 2
				? FORBIDDEN : LIKED);

		SiteShaping shaping = shaping(Map.of(FORBIDDEN, 100, LIKED, 0), List.of(LIKED));
		FoundingTile chosen = TileSelector.over(ground).choose(REGION, shaping).orElseThrow();

		assertEquals(LIKED, ground.biomeAt(chosen.position()),
				"the founding stood in country its own start_biome does not name; the filter is being "
						+ "read as a weight, which founds everywhere");
	}

	/**
	 * The other direction, which is the one a forgotten weight produces: a biome nothing weighs is
	 * still foundable. An empty support table is neutral, and only the filter says no.
	 */
	@Test
	void groundNobodyWeighedIsStillGroundAPeopleMayFoundOn() {
		Ground ground = new Ground(tile -> LIKED);
		SiteShaping shaping = shaping(Map.of(), List.of(LIKED));

		assertTrue(TileSelector.over(ground).choose(REGION, shaping).isPresent(),
				"a region of unweighted but permitted country founded nobody; a weight of zero is "
						+ "being read as a refusal, which is the filter's answer and not the "
						+ "table's");
	}

	/**
	 * And the third face of it: a neighbour the founder could <em>not</em> stand on still pulls the
	 * score toward itself. The weight is consulted for the whole neighbourhood and the filter for the
	 * candidate alone — a people is drawn to country it likes even when the tile it takes is only
	 * beside it.
	 */
	@Test
	void countryAFounderMayNotStandOnStillPullsItCloser() {
		TilePos lure = TilePos.in(REGION, 5, 5);

		Ground ground = new Ground(tile -> lure.equals(tile) ? FORBIDDEN : LIKED);
		SiteShaping shaping = shaping(Map.of(FORBIDDEN, 100, LIKED, 1), List.of(LIKED));

		FoundingTile chosen = TileSelector.over(ground).choose(REGION, shaping).orElseThrow();

		assertTrue(square(lure, 1).contains(chosen.position()),
				"the founding ignored the country next door because it could not found in it; the "
						+ "filter is being applied to the neighbourhood instead of to the candidate");
		assertNotEquals(lure, chosen.position(), "the founding stood on the tile it may not stand on");
	}

	/**
	 * <b>The rejects run cheapest-first, and it is observable rather than asserted.</b> A region every
	 * tile of which the founder refuses costs not one read of the expensive tier: the filter answers
	 * off ground already in hand, and DF's fourth reject is the only one that does any work.
	 */
	@Test
	void groundNoFounderWantsIsRefusedWithoutTouchingTheExpensiveTier() {
		Ground ground = new Ground(tile -> FORBIDDEN);
		SiteShaping shaping = shaping(Map.of(FORBIDDEN, 100), List.of(LIKED));

		assertTrue(TileSelector.over(ground).choose(REGION, shaping).isEmpty(),
				"a region with no ground its founder will found on produced a founding");

		assertEquals(0, ground.buildableCalls,
				"the scan paid for terrain on a tile the founder's own biome list had already "
						+ "refused; the four rejects are ordered by price and this is the price");
	}

	/**
	 * And the third reject bounds the fourth. A region of uniform ground is one long tie, so the
	 * expensive check runs once — for the first candidate, which is the only one that improves on the
	 * running best.
	 */
	@Test
	void theExpensiveRejectIsPaidOncePerImprovementAndNotOncePerTile() {
		Ground ground = new Ground(tile -> LIKED);
		SiteShaping shaping = shaping(Map.of(LIKED, 10), List.of(LIKED));

		assertTrue(TileSelector.over(ground).choose(REGION, shaping).isPresent());

		assertEquals(1, ground.buildableCalls,
				"a region of identical tiles cost " + ground.buildableCalls + " terrain reads; ties "
						+ "are reaching the expensive reject, which makes the scan's cost the tile "
						+ "count rather than the number of times the best actually improved");

		assertEquals((EDGE + 2) * (EDGE + 2), ground.surveyCalls,
				"the cheap tier is a bulk pass over the region and its apron, once each");
	}

	/**
	 * {@code has_site} at the granularity it belongs to. Two civilizations seated in one crowded
	 * region take two tiles of it — which is the rule §59.1 refused to apply to regions, because
	 * doing so there would have dealt each region to one civilization.
	 */
	@Test
	void twoFoundingsInOneRegionDoNotStandOnOneTile() {
		Ground ground = new Ground(tile -> LIKED);
		SiteShaping shaping = shaping(Map.of(LIKED, 10), List.of(LIKED));
		TileSelector selector = TileSelector.over(ground);

		FoundingTile first = selector.choose(REGION, shaping).orElseThrow();
		FoundingTile second = selector.choose(REGION, shaping).orElseThrow();

		assertNotEquals(first.position(), second.position(),
				"two civilizations founded on one tile; has_site is not being applied");
		assertTrue(selector.holdsSite(first.position()));
		assertEquals(2, selector.sites());
	}

	/** A region can be filled until its ground runs out, and then it refuses — which is the retry. */
	@Test
	void aRegionRunsOutOfTilesRatherThanOutOfRoom() {
		TilePos only = TilePos.in(REGION, 7, 7);

		Ground ground = new Ground(tile -> only.equals(tile) ? LIKED : FORBIDDEN);
		SiteShaping shaping = shaping(Map.of(LIKED, 5), List.of(LIKED));
		TileSelector selector = TileSelector.over(ground);

		assertEquals(only, selector.choose(REGION, shaping).orElseThrow().position());
		assertTrue(selector.choose(REGION, shaping).isEmpty(),
				"the region's one foundable tile founded twice; the second founding has nowhere to go "
						+ "and a refusal is what erases the region and sends the civilization "
						+ "elsewhere (§59.15)");
	}

	/** The fourth reject does refuse, and the scan carries on past it rather than stopping. */
	@Test
	void groundThatWillNotCarryASettlementIsRefusedAndTheScanGoesOn() {
		TilePos best = TilePos.in(REGION, 3, 3);

		Ground ground = new Ground(tile -> LIKED, tile -> false, tile -> !best.equals(tile));
		SiteShaping shaping = shaping(Map.of(LIKED, 5), List.of(LIKED));

		FoundingTile chosen = TileSelector.over(ground).choose(REGION, shaping).orElseThrow();

		assertNotEquals(best, chosen.position(),
				"the founding stood on ground the expensive reject refused");
		assertEquals(REGION, chosen.position().region());
	}

	/**
	 * The mountain flag is the chosen tile's own answer. It used to be the region's majority, which
	 * made a hall on the one meadow in a range a hall dug into rock.
	 */
	@Test
	void theMountainFlagIsTheTilesAndNotTheRegions() {
		TilePos peak = TilePos.in(REGION, 6, 6);

		Ground ground = new Ground(tile -> LIKED, tile -> false, tile -> true,
				tile -> peak.equals(tile));

		SiteShaping shaping = shaping(Map.of(LIKED, 1), List.of(LIKED));
		TileSelector selector = TileSelector.over(ground);

		List<FoundingTile> founded = new ArrayList<>();

		// Every tile is worth the same, so the scan works through them in order and one of them is the
		// peak: the flag has to follow the tile rather than the region they all share.
		for (int attempt = 0; attempt < EDGE * EDGE; attempt++) {
			founded.add(selector.choose(REGION, shaping).orElseThrow());
		}

		assertTrue(founded.stream().anyMatch(FoundingTile::mountain),
				"nothing founded on the region's one peak was dug into it");
		assertTrue(founded.stream().anyMatch(tile -> !tile.mountain()),
				"every founding in a region with one peak in it came out mountainous; the flag is "
						+ "being read off something the whole region shares");

		for (FoundingTile tile : founded) {
			assertEquals(peak.equals(tile.position()), tile.mountain(),
					tile.position() + " disagrees with the ground under it");
		}
	}

	// ---- fixtures ----

	/** A stated world: a biome per tile, and three yes/no answers about it. */
	private static final class Ground implements TileProbe {
		private final java.util.function.Function<TilePos, Identifier> biomes;
		private final Predicate<TilePos> savage;
		private final Predicate<TilePos> buildable;
		private final Predicate<TilePos> mountain;

		private int surveyCalls;
		private int buildableCalls;

		private Ground(java.util.function.Function<TilePos, Identifier> biomes) {
			this(biomes, tile -> false);
		}

		private Ground(java.util.function.Function<TilePos, Identifier> biomes,
				Predicate<TilePos> savage) {
			this(biomes, savage, tile -> true);
		}

		private Ground(java.util.function.Function<TilePos, Identifier> biomes,
				Predicate<TilePos> savage, Predicate<TilePos> buildable) {
			this(biomes, savage, buildable, tile -> false);
		}

		private Ground(java.util.function.Function<TilePos, Identifier> biomes,
				Predicate<TilePos> savage, Predicate<TilePos> buildable, Predicate<TilePos> mountain) {
			this.biomes = biomes;
			this.savage = savage;
			this.buildable = buildable;
			this.mountain = mountain;
		}

		private Identifier biomeAt(TilePos tile) {
			return biomes.apply(tile);
		}

		@Override
		public TileTerrain surveyOf(TilePos tile) {
			surveyCalls++;

			return new TileTerrain(biomes.apply(tile), new TerrainClass(true, mountain.test(tile),
					savage.test(tile), RegionAlignment.NORMAL));
		}

		@Override
		public boolean buildable(TilePos tile) {
			buildableCalls++;

			return buildable.test(tile);
		}
	}

	/** A template's shaping, cut down to the two fields tile selection reads. */
	private static SiteShaping shaping(Map<Identifier, Integer> support, List<Identifier> found) {
		return SiteShaping.of(BiomeSupport.of(support), found, found, List.of(),
				List.of(SiteTypes.MOUNTAIN_HALL), SiteShaping.FarmingGates.NONE);
	}

	/** The tiles within {@code radius} of {@code centre}, inclusive. */
	private static Set<TilePos> square(TilePos centre, int radius) {
		Set<TilePos> tiles = new HashSet<>();

		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				tiles.add(centre.offset(dx, dz));
			}
		}

		return tiles;
	}

	private static boolean onTheRim(TilePos tile) {
		TilePos corner = TilePos.in(tile.region(), 0, 0);
		int localX = tile.x() - corner.x();
		int localZ = tile.z() - corner.z();

		return localX == 0 || localZ == 0 || localX == EDGE - 1 || localZ == EDGE - 1;
	}

	/** Row-major index of a tile inside its region, for stating halves of one. */
	private static int tileIndex(TilePos tile, RegionPos region) {
		TilePos corner = TilePos.in(region, 0, 0);

		return (tile.x() - corner.x()) * EDGE + (tile.z() - corner.z());
	}
}
