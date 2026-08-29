package com.dwarfcraft.sim.region;

import com.dwarfcraft.registry.ModBiomeTags;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.Objects;

/**
 * The region survey's one contact with Minecraft: reads the generator, and classifies (§59.1).
 *
 * <p>Everything world-shaped in the survey is here, which is why it is so short. What it produces is
 * a {@link TerrainClass} — four bits and an enum — and the arithmetic that turns those into a
 * region's score never sees a biome, a height or a registry.
 *
 * <h2>Generated, not loaded</h2>
 *
 * <p><b>No chunk is created, loaded or kept.</b> The survey runs at world creation over every
 * civilized region — thousands of them, most of which the player will never visit — and generating
 * that much world to look at it would be a catch-up pass over the whole map, which is the thing
 * §S7.3 exists to forbid. {@link ChunkGenerator#getBaseHeight} and {@link
 * BiomeSource#getNoiseBiome} both answer from the noise router alone, so this asks the generator
 * what it <em>would</em> put there and never makes it put anything there.
 *
 * <h2>Why the height lookup is paid for</h2>
 *
 * <p>The cheap way to classify a column is to sample the biome at a fixed height, and it is wrong in
 * exactly the place that matters most. Vanilla's overworld parameter list keys surface biomes to a
 * climate {@code depth} near zero and the cave biomes to a depth well above it, and {@code depth} is
 * a function of how far the sample sits below the terrain. A sample taken at sea level under a
 * jagged peak is two hundred blocks underground and comes back a cave — so <b>the fixed-height
 * shortcut classifies mountains as caves</b>, and the mountain arm is the one term this whole survey
 * exists to make live. So the surface is found first and the biome read there.
 *
 * <p>That makes {@link ChunkGenerator#getBaseHeight} the survey's whole cost: it runs a noise column
 * per sample, and everything else here is a climate lookup beside it. The sampling resolution in
 * {@link RegionSurveyor} is chosen against that and nothing else.
 *
 * <h2>The second sample, and the only thing it is allowed to say</h2>
 *
 * <p>A column is also read {@link #UNDERWORLD_Y deep underground}, and <b>only its alignment is
 * kept</b>. The deep dark is the one place Minecraft itself builds that reads as evil country, and
 * it is a cave biome — invisible to a surface sample, and so unreachable by a survey that took only
 * one. Reading it costs a climate lookup rather than a second noise column, because the depth is
 * fixed rather than found.
 *
 * <p>It is confined to alignment because the rest would be nonsense: what is underneath a place does
 * not make it habitable, highland, or wild. Alignment is the one term where the underneath is the
 * point — which is also §S3.7's reading of where evil comes from.
 *
 * <h2>Both readers of the world, in one class (§59.2)</h2>
 *
 * <p>This is also the {@link TileProbe}, and it is one class rather than two because the expensive
 * half is the same expensive half. {@link #classify} and {@link #surveyOf} are the same height
 * sample and the same climate lookup; the only difference is that the selector is told the biome's
 * id and the survey is not, which is a fact about who may read what rather than about what the world
 * costs to ask. Two classes would have run the noise column twice to answer one question.
 *
 * <p>{@link #buildable} is the one thing here that is not shared, and it is DF's fourth reject: the
 * tier below the world tile, read for one candidate tile at a time and never in bulk.
 */
public final class LevelRegionProbe implements RegionProbe, TileProbe {
	/**
	 * The depth the second sample is taken at: below the deepest ordinary cave, in the band the deep
	 * dark occupies.
	 *
	 * <p>A fixed depth rather than one found relative to the surface, because the deep dark is placed
	 * by absolute height in the noise router and following the terrain down would sample a different
	 * band under a mountain than under a plain.
	 */
	public static final int UNDERWORLD_Y = -40;

	/**
	 * How many columns on a side {@link #buildable} samples inside one tile.
	 *
	 * <p>Four, so sixteen samples — <b>the one derivable tier below the world tile and nothing under
	 * it</b> (§59.3). DF's selector reads elevation against sea level over the tile and its
	 * neighbours at the resolution below the world map; ours reads the same relation over the tile's
	 * own sub-columns, because our neighbours are already candidates in their own right and are
	 * scored as such. Sixteen noise columns is the whole price of the reject, and the scan is
	 * arranged so it is paid only when the running best improves.
	 */
	public static final int BUILDABLE_SAMPLES_PER_EDGE = 4;

	private final ChunkGenerator generator;

	private final BiomeSource biomes;

	private final RandomState randomState;

	private final Climate.Sampler sampler;

	private final LevelHeightAccessor heights;

	private LevelRegionProbe(ChunkGenerator generator, RandomState randomState,
			LevelHeightAccessor heights) {
		this.generator = generator;
		this.biomes = generator.getBiomeSource();
		this.randomState = randomState;
		this.sampler = randomState.sampler();
		this.heights = heights;
	}

	/**
	 * A probe over {@code level}'s generator.
	 *
	 * <p>The overworld, in every caller there is. A region is a column of the overworld (§S4) and the
	 * other dimensions have no regions to survey, so this takes the level it is going to describe
	 * rather than a server it would have to pick one from.
	 */
	public static LevelRegionProbe over(ServerLevel level) {
		Objects.requireNonNull(level, "level");

		return new LevelRegionProbe(level.getChunkSource().getGenerator(),
				level.getChunkSource().randomState(), level);
	}

	@Override
	public TerrainClass classify(int blockX, int blockZ) {
		return describe(blockX, blockZ).ground();
	}

	@Override
	public TileTerrain surveyOf(TilePos tile) {
		Objects.requireNonNull(tile, "tile");

		return describe(tile.centerBlockX(), tile.centerBlockZ());
	}

	/**
	 * DF's fourth reject: whether {@code tile} is more dry ground than water.
	 *
	 * <p><b>A majority rather than every column, because the coast is the point.</b> The region score
	 * pulls a mountain people toward the places where the mountains meet something else, and open
	 * water is one of the things they meet (§59.1) — a rule that refused any tile with a wet column
	 * in it would reject exactly the ground the arm above it just recommended. What this refuses is a
	 * tile that is mostly water: a lake, a fjord, or the sea itself lapping into a region that scored
	 * well for its rim.
	 *
	 * <p><b>River presence is not read, and that is a stated gap rather than an oversight.</b> DF's
	 * selector tests two int16 sentinels for a river and the entry records that it reads them without
	 * recording what it does with the answer. Implementing it would mean choosing whether a river
	 * attracts or repels, which is an original design decision taken inside a transcription — so the
	 * term is left out until the sign is known, and the tile's own ground is the whole of the check.
	 */
	@Override
	public boolean buildable(TilePos tile) {
		Objects.requireNonNull(tile, "tile");

		int seaLevel = generator.getSeaLevel();
		int step = TilePos.SIZE_BLOCKS / BUILDABLE_SAMPLES_PER_EDGE;
		int first = step / 2;
		int dry = 0;

		for (int sx = 0; sx < BUILDABLE_SAMPLES_PER_EDGE; sx++) {
			for (int sz = 0; sz < BUILDABLE_SAMPLES_PER_EDGE; sz++) {
				int blockX = tile.minBlockX() + first + sx * step;
				int blockZ = tile.minBlockZ() + first + sz * step;

				if (surfaceY(blockX, blockZ) > seaLevel) {
					dry++;
				}
			}
		}

		int samples = BUILDABLE_SAMPLES_PER_EDGE * BUILDABLE_SAMPLES_PER_EDGE;

		return 2 * dry > samples;
	}

	/**
	 * One column read whole: the biome it is in and the four terms the survey counts.
	 *
	 * <p>The one place the height sample happens, so a caller that needs both the ground and the
	 * biome id pays for one noise column rather than two.
	 */
	private TileTerrain describe(int blockX, int blockZ) {
		Holder<Biome> surface = biomeAt(blockX, surfaceY(blockX, blockZ), blockZ);

		return new TileTerrain(idOf(surface, blockX, blockZ), groundOf(surface, blockX, blockZ));
	}

	private TerrainClass groundOf(Holder<Biome> surface, int blockX, int blockZ) {
		if (surface.is(ModBiomeTags.UNINHABITABLE)) {
			// Not merely "unaligned ocean": TerrainClass refuses a water column that carries any other
			// term, because every one of them is counted out of the habitable area this column is not
			// part of. Returning the constant is what says that in one place.
			return TerrainClass.OCEAN;
		}

		return new TerrainClass(true, surface.is(ModBiomeTags.MOUNTAINOUS),
				surface.is(ModBiomeTags.SAVAGE), alignmentOf(surface, blockX, blockZ));
	}

	/**
	 * The biome's registry id, which is what a template's tables are keyed by.
	 *
	 * <p>Throws on a holder with no key rather than substituting one. Every biome the noise source
	 * hands back is a registry entry, so an unkeyed one is a generator this code does not understand
	 * — and the quiet alternative is a tile that matches no founding list and no support weight,
	 * which reads as ordinary unattractive ground rather than as the defect it is.
	 */
	private static Identifier idOf(Holder<Biome> biome, int blockX, int blockZ) {
		return biome.unwrapKey()
				.orElseThrow(() -> new IllegalStateException("the biome at " + blockX + "," + blockZ
						+ " is not a registry entry and has no id; tile selection reads a template's "
						+ "founding list and support table by that id, so an unnamed biome is ground "
						+ "no people can be told anything about"))
				.identifier();
	}

	private int surfaceY(int blockX, int blockZ) {
		return generator.getBaseHeight(blockX, blockZ, Heightmap.Types.WORLD_SURFACE_WG, heights,
				randomState);
	}

	/**
	 * The alignment of a land column: what is on it, and failing that what is under it.
	 *
	 * <p><b>The surface has the first word and the deep sample is only consulted when it says
	 * nothing.</b> A meadow over a deep dark is a meadow; the underworld colours a place that has no
	 * character of its own rather than overruling one that has. That also keeps the second sample off
	 * the hot path for the majority of columns, which are ordinary country over ordinary stone.
	 */
	private RegionAlignment alignmentOf(Holder<Biome> surface, int blockX, int blockZ) {
		if (surface.is(ModBiomeTags.EVIL_LAND)) {
			return RegionAlignment.EVIL;
		}

		if (surface.is(ModBiomeTags.GOOD_LAND)) {
			return RegionAlignment.GOOD;
		}

		return biomeAt(blockX, UNDERWORLD_Y, blockZ).is(ModBiomeTags.EVIL_LAND)
				? RegionAlignment.EVIL
				: RegionAlignment.NORMAL;
	}

	private Holder<Biome> biomeAt(int blockX, int blockY, int blockZ) {
		return biomes.getNoiseBiome(QuartPos.fromBlock(blockX), QuartPos.fromBlock(blockY),
				QuartPos.fromBlock(blockZ), sampler);
	}
}
