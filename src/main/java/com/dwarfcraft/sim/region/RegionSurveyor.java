package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Turns ground into the four counts region selection scores on: the producer {@link RegionCharacter}
 * was written without and the whole of the founding system has been waiting on (§59.1).
 *
 * <p><b>Arithmetic only, and no Minecraft in reach.</b> Everything world-shaped is behind {@link
 * RegionProbe}, so what is here is a grid walk and five counters, drivable from a hand-written map
 * in a test without standing up a chunk generator, a registry or a level.
 *
 * <h2>DF counts tiles; a region of ours is one fixed square, so the square is subdivided</h2>
 *
 * <p>This is the translation the whole task turns on and it is worth stating plainly. <b>A DF region
 * is an irregular blob of world tiles and its size is the count of them</b>, which is why {@code
 * size − origsavagenum} spreads at all: regions genuinely differ in how big they are. <b>A region of
 * ours is a 512-block square and every one of them is the same size</b>, so transcribing DF's line
 * literally yields one constant for the entire world and a base term that ranks nothing.
 *
 * <p>The half of DF's meaning that survives the fixed grid is not <em>how big</em> but <em>how much
 * of it can be lived in</em>, and that does differ: a region three quarters ocean is a small place
 * whatever its coordinates say. So the square is cut into {@link #TILES_PER_REGION} survey tiles and
 * the counts are counts of those. It is DF's arithmetic over our geometry rather than DF's numbers
 * copied across, and the two are not the same act.
 *
 * <p><b>The resolution is set by what the height lookup costs, and it is a budget rather than a
 * measurement.</b> One sample per {@link #TILE_CHUNKS}×{@link #TILE_CHUNKS} chunks puts a region at
 * 16×16, which is squarely inside the tens-to-hundreds of tiles a DF region spans — and that is the
 * scale the {@code +100000} override needs ordinary regions to score on if it is to stay an override
 * rather than a bonus. Going finer is a straight multiple of the cost below; going coarser stops
 * resolving the mountain rims the whole mountain arm exists to find.
 *
 * <h2>The apron: a region's rim is not always inside it</h2>
 *
 * <p>Boundary tiles are mountain tiles that touch something that is not mountain, so a tile at the
 * region's edge cannot be judged without looking at the column past it. Sampling only the region's
 * own tiles would make a region that is mountain from edge to edge score <b>zero</b> on the mountain
 * arm — the interior of a massif, correctly — even when it is in fact the near half of a range that
 * ends in the plains one region over. So a one-tile apron is sampled outside the region and read for
 * adjacency only: it never counts toward area, savagery or alignment, because those are facts about
 * the region and the apron is not in it.
 *
 * <p>That costs {@code 18² / 16² }— about a quarter again — and buys the difference between a
 * mountain range having edges and every large one being worth nothing.
 *
 * <h2>What is measured and what is merely declared</h2>
 *
 * <p>Land and highland are read off Minecraft, which already says both. <b>Savagery and alignment
 * are not read off anything</b>, because Minecraft generates no savagery field and no good or evil
 * country; they arrive as biome tags the mod ships, which is a judgment stated as data rather than
 * an arithmetic pretending to be a measurement. {@link TerrainClass} carries that argument in full.
 */
public final class RegionSurveyor {
	/**
	 * How many chunks on a side one survey tile covers.
	 *
	 * <p><b>Defined by {@link TilePos} rather than repeated from it</b>, because the tile the survey
	 * counts and the tile a civilization is founded on are one tile (§59.2). Two definitions free to
	 * drift would let a region be scored on ground the selector never looks at, and neither side
	 * could see the disagreement. The dial lives there; the names stay here because this is what
	 * reads them, and the cost still moves as its square.
	 */
	public static final int TILE_CHUNKS = TilePos.SIZE_CHUNKS;

	/** Survey tiles along one edge of a region. */
	public static final int TILES_PER_EDGE = TilePos.PER_REGION_EDGE;

	/** Survey tiles in a region: the area of a region that is habitable everywhere. */
	public static final int TILES_PER_REGION = TilePos.PER_REGION;

	/** One survey tile's edge in blocks. */
	public static final int TILE_BLOCKS = TilePos.SIZE_BLOCKS;

	/**
	 * How much of a region's habitable land must carry one alignment before the region takes it.
	 *
	 * <p>A quarter, and it is a threshold rather than a majority because DF's evil regions are not
	 * uniformly evil either — a region is the goblins' country if a serious part of it is, not if all
	 * of it is. Below this the region is {@link RegionAlignment#NORMAL}, which is the answer for a
	 * place with a dark corner rather than a dark character.
	 */
	public static final int ALIGNMENT_SHARE_DENOMINATOR = 4;

	static {
		// The unsurveyed stand-in is meant to be a wholly habitable, featureless region of the
		// ordinary size. If the resolution here changes and that constant does not, every region the
		// survey failed to reach silently outranks or underranks every region it did reach.
		if (RegionCharacter.UNSURVEYED_SIZE != TILES_PER_REGION) {
			throw new IllegalStateException("an unsurveyed region is worth "
					+ RegionCharacter.UNSURVEYED_SIZE + " tiles but a surveyed one holds "
					+ TILES_PER_REGION + "; the stand-in has to be a full region on the survey's own "
					+ "scale or it is not a stand-in for anything");
		}

		if (RegionPos.SIZE_CHUNKS % TILE_CHUNKS != 0) {
			throw new IllegalStateException("a region of " + RegionPos.SIZE_CHUNKS + " chunks does "
					+ "not divide into survey tiles of " + TILE_CHUNKS);
		}
	}

	private RegionSurveyor() {
	}

	/**
	 * Surveys every region of {@code extent} with {@code probe}.
	 *
	 * <p><b>Total over the extent</b>, which is what lets {@link CivSeats} stop having an unsurveyed
	 * case in a real world: every civilized region gets a measured character, so no founding path
	 * hands region selection a region nobody looked at.
	 *
	 * <p>Ordered by {@link CivilizedExtent#ordered()} rather than by the set's own iteration. Nothing
	 * here depends on the order — the probe is pure and the survey is a map — but the log line that
	 * reports progress does, and a scan whose order changed between JVMs would make two runs of one
	 * seed report differently while producing the same world.
	 */
	public static RegionSurvey survey(CivilizedExtent extent, RegionProbe probe) {
		Objects.requireNonNull(extent, "extent");
		Objects.requireNonNull(probe, "probe");

		Map<RegionPos, RegionCharacter> characters = new HashMap<>(extent.size());

		for (RegionPos region : extent.ordered()) {
			characters.put(region, surveyOne(region, probe));
		}

		return RegionSurvey.of(characters);
	}

	/**
	 * What one region is like, from {@link #TILES_PER_REGION} samples inside it and an apron of them
	 * around it.
	 *
	 * <p>The grid is indexed with the apron included, so index {@code 0} and {@code TILES_PER_EDGE+1}
	 * are outside the region on each axis and the region's own tiles run {@code 1..TILES_PER_EDGE}.
	 * Every count below walks the inner range; only {@link #boundary} reads past it.
	 */
	public static RegionCharacter surveyOne(RegionPos region, RegionProbe probe) {
		Objects.requireNonNull(region, "region");
		Objects.requireNonNull(probe, "probe");

		int span = TILES_PER_EDGE + 2;
		TerrainClass[][] grid = new TerrainClass[span][span];

		for (int gx = 0; gx < span; gx++) {
			for (int gz = 0; gz < span; gz++) {
				// The tile's centre column, not its corner: a corner sample sits on the seam between
				// two tiles and on the region boundary it sits on the seam between two regions, which
				// would make one column decide two regions' edges.
				int blockX = region.minBlockX() + (gx - 1) * TILE_BLOCKS + TILE_BLOCKS / 2;
				int blockZ = region.minBlockZ() + (gz - 1) * TILE_BLOCKS + TILE_BLOCKS / 2;

				TerrainClass sample = probe.classify(blockX, blockZ);

				if (sample == null) {
					throw new IllegalStateException("the region probe declined to classify the column "
							+ blockX + "," + blockZ + "; a survey that can answer nothing about a "
							+ "place would put region selection's optional back and make a region "
							+ "ineligible rather than unattractive");
				}

				grid[gx][gz] = sample;
			}
		}

		int size = 0;
		int savage = 0;
		int mountainous = 0;
		int boundary = 0;
		int savageBoundary = 0;
		int good = 0;
		int evil = 0;

		for (int gx = 1; gx <= TILES_PER_EDGE; gx++) {
			for (int gz = 1; gz <= TILES_PER_EDGE; gz++) {
				TerrainClass tile = grid[gx][gz];

				if (!tile.land()) {
					continue;
				}

				size++;

				if (tile.savage()) {
					savage++;
				}

				switch (tile.alignment()) {
					case GOOD -> good++;
					case EVIL -> evil++;
					case NORMAL -> {
					}
				}

				if (!tile.mountainous()) {
					continue;
				}

				mountainous++;

				if (boundary(grid, gx, gz)) {
					boundary++;

					if (tile.savage()) {
						savageBoundary++;
					}
				}
			}
		}

		// A strict majority, because DF gives a region one type and this is that question asked of a
		// square that may hold two kinds of country. Ties go to the area arm: a region half in the
		// mountains is not a mountain range, and scoring it by its rim would hand it the score of a
		// place it is only half of.
		boolean mountains = 2 * mountainous > size;

		return new RegionCharacter(mountains, size, savage, boundary, savageBoundary,
				alignmentOf(good, evil, size));
	}

	/**
	 * Whether the mountain tile at {@code (gx, gz)} touches something that is not mountain.
	 *
	 * <p>Orthogonal neighbours only: a diagonal touch is a corner rather than an edge, and counting
	 * it would give a checkerboard of peaks and valleys the boundary count of a coastline.
	 *
	 * <p><b>Open water counts as the other side of the edge</b>, which is the whole of why a coastal
	 * range is the most attractive ground a mountain people can be founded on — it is where the
	 * mountains meet something else, and DF's arm is about meeting something else rather than about
	 * meeting habitable land specifically.
	 */
	private static boolean boundary(TerrainClass[][] grid, int gx, int gz) {
		return !grid[gx - 1][gz].mountainous()
				|| !grid[gx + 1][gz].mountainous()
				|| !grid[gx][gz - 1].mountainous()
				|| !grid[gx][gz + 1].mountainous();
	}

	/**
	 * Which alignment a region of {@code size} habitable tiles takes, given how many of them are good
	 * and how many evil.
	 *
	 * <p>The larger of the two wins and only if it clears {@link #ALIGNMENT_SHARE_DENOMINATOR}; an
	 * exact tie is {@link RegionAlignment#NORMAL}, because a place equally good and evil is not
	 * half of each — it is a region whose character the survey could not name, and naming it anyway
	 * by an arbitrary side would decide where a civilization is founded on a coin the world did not
	 * flip.
	 */
	private static RegionAlignment alignmentOf(int good, int evil, int size) {
		if (size == 0 || good == evil) {
			return RegionAlignment.NORMAL;
		}

		int aligned = Math.max(good, evil);

		if (aligned * ALIGNMENT_SHARE_DENOMINATOR < size) {
			return RegionAlignment.NORMAL;
		}

		return good > evil ? RegionAlignment.GOOD : RegionAlignment.EVIL;
	}
}
