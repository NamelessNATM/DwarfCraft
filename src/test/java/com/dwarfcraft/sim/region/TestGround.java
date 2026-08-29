package com.dwarfcraft.sim.region;

import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * A hand-written world for the tests that found civilizations: ground every shipped people will
 * stand on, and no generator anywhere near it (§59.2).
 *
 * <p><b>It exists because the founding biome list is a real filter as of F2.3.</b> Before it, a test
 * could hand the founding {@link RegionSurvey#UNSURVEYED} and every civilization would be seated
 * wherever the score sent it; now a people that founds only in the mountains refuses a region with
 * no mountain tile in it, and a fixture whose whole world was one biome would fail two of the three
 * shipped templates out of every world — which is the founding working, and useless as a fixture.
 *
 * <p>So the tiles cycle through one founding biome per shipped template plus one biome nobody
 * founds in. Every region holds a quarter of each, which means every people has somewhere to stand
 * in every region, and the tile that is nobody's is what keeps the filter from being trivially
 * satisfied — a scan that ignored it would found on tiles no template names.
 *
 * <p>Not a claim about Minecraft. This is a stated world, the way {@code RegionSurveyorTest}'s
 * probes are, and it says nothing about where these biomes actually occur.
 */
public final class TestGround implements TileProbe {
	/** Founding country for the mountain template, and the only tile here that is highland. */
	public static final Identifier PEAKS = Identifier.withDefaultNamespace("jagged_peaks");

	/** Founding country for the forest template. */
	public static final Identifier FOREST = Identifier.withDefaultNamespace("forest");

	/** Founding country for the evil template, and for the forest one as well. */
	public static final Identifier DARK_FOREST = Identifier.withDefaultNamespace("dark_forest");

	/** Ground no shipped template founds in: what the filter is supposed to keep a site off. */
	public static final Identifier PLAINS = Identifier.withDefaultNamespace("plains");

	private static final List<Identifier> CYCLE = List.of(PEAKS, FOREST, DARK_FOREST, PLAINS);

	/** Every tile of it is dry, unsavage land that somebody could found on. */
	public static final TestGround EVERYWHERE = new TestGround();

	private TestGround() {
	}

	@Override
	public TileTerrain surveyOf(TilePos tile) {
		Identifier biome = CYCLE.get(Math.floorMod(tile.x() + tile.z(), CYCLE.size()));

		return new TileTerrain(biome, new TerrainClass(true, PEAKS.equals(biome), false,
				RegionAlignment.NORMAL));
	}

	@Override
	public boolean buildable(TilePos tile) {
		return true;
	}
}
