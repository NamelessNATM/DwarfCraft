package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import org.junit.jupiter.api.Test;

import java.util.Set;

/**
 * F2.10's arithmetic: what a grid of ground becomes when region selection is the thing reading it
 * (§59.1).
 *
 * <p><b>No world, no generator, no registry.</b> Every test here drives {@link RegionProbe} with a
 * hand-written rule, which is the whole reason the probe is an interface — the Minecraft half is a
 * biome lookup with nothing to get wrong, and the half worth testing is the counting.
 *
 * <p>The counts these assert are the four DF scores on, and the two that are only meaningful once
 * the square is subdivided — habitable area and mountain rim — get most of the attention, because
 * they are the two that a fixed grid could most easily have turned into constants.
 */
class RegionSurveyorTest {
	private static final RegionPos ORIGIN = new RegionPos(0, 0);

	private static final int TILES = RegionSurveyor.TILES_PER_REGION;

	/** The rim of a region that is mountain to its own edge: the outer ring of its survey grid. */
	private static final int RIM = TILES
			- (RegionSurveyor.TILES_PER_EDGE - 2) * (RegionSurveyor.TILES_PER_EDGE - 2);

	@Test
	void featurelessLandSurveysAsAWholeRegionAndScoresLikeTheUnsurveyedStandIn() {
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN, (x, z) -> TerrainClass.PLAIN);

		assertEquals(TILES, character.size());
		assertEquals(0, character.savageTiles());
		assertFalse(character.mountains());

		// The stand-in is supposed to be a full, featureless region on the survey's own scale. If
		// these two ever disagree, a region the survey missed silently out- or under-ranks every
		// region it reached — which is what RegionSurveyor's static check exists to prevent.
		assertEquals(RegionCharacter.UNSURVEYED_SIZE, character.size());
		assertEquals(RegionCharacter.UNSURVEYED.attractiveness(), character.attractiveness());
	}

	/**
	 * The one thing that makes a fixed square vary in size at all. DF's regions differ in area
	 * because they are blobs; ours differ because some of them are mostly water.
	 */
	@Test
	void oceanIsNotCountedIntoAHabitableArea() {
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN,
				(x, z) -> x < ORIGIN.centerBlockX() ? TerrainClass.OCEAN : TerrainClass.PLAIN);

		assertEquals(TILES / 2, character.size());
		assertEquals(TILES / 2, character.attractiveness());
	}

	@Test
	void aRegionWithNoLandAtAllIsWorthNothingAndIsStillARegion() {
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN, (x, z) -> TerrainClass.OCEAN);

		assertEquals(0, character.size());
		assertEquals(0, character.attractiveness());
		assertFalse(character.mountains());
		assertEquals(RegionAlignment.NORMAL, character.alignment());
	}

	@Test
	void savageGroundIsSubtractedFromTheAreaOutright() {
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN,
				(x, z) -> z < ORIGIN.centerBlockZ() ? savage() : TerrainClass.PLAIN);

		assertEquals(TILES, character.size());
		assertEquals(TILES / 2, character.savageTiles());
		assertEquals(TILES / 2, character.attractiveness());
	}

	/**
	 * DF gives a region one type. Ours has to decide it from a square that may hold two kinds of
	 * country, and a bare majority is not enough — a region half in the mountains would otherwise be
	 * scored by a rim it only half owns.
	 */
	@Test
	void mountainsNeedAStrictMajorityAndAnEvenSplitTakesTheAreaArm() {
		assertFalse(RegionSurveyor.surveyOne(ORIGIN,
				(x, z) -> z < ORIGIN.centerBlockZ() ? mountain() : TerrainClass.PLAIN).mountains());

		assertTrue(RegionSurveyor.surveyOne(ORIGIN, (x, z) -> mountain()).mountains());
	}

	/**
	 * The mountain arm's whole point: the middle of a massif is worth nothing, its rim is worth all of
	 * it. And the rim exists only because the survey looks one tile past the region — without the
	 * apron this region is mountain in every direction it can see and scores zero.
	 */
	@Test
	void aMountainRegionIsMeasuredByItsRimAndTheRimComesFromTheApron() {
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN,
				(x, z) -> ORIGIN.containsBlock(x, z) ? mountain() : TerrainClass.PLAIN);

		assertTrue(character.mountains());
		assertEquals(TILES, character.size());
		assertEquals(RIM, character.boundaryTiles());
		assertEquals(RIM, character.attractiveness());

		// The bulk contributes nothing at all: the area arm would have said TILES, and the arm
		// replaces it rather than adding to it.
		assertTrue(character.attractiveness() < character.size());
	}

	@Test
	void theInteriorOfAMassifIsWorthNothing() {
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN, (x, z) -> mountain());

		assertTrue(character.mountains());
		assertEquals(0, character.boundaryTiles());
		assertEquals(0, character.attractiveness());
	}

	/** A coast is where mountains meet something else, which is what the arm is about. */
	@Test
	void openWaterIsTheOtherSideOfAMountainEdge() {
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN,
				(x, z) -> ORIGIN.containsBlock(x, z) ? mountain() : TerrainClass.OCEAN);

		assertTrue(character.mountains());
		assertEquals(RIM, character.boundaryTiles());
	}

	@Test
	void savageRimIsTakenOutOfTheRimAndNotOutOfTheBulk() {
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN, (x, z) -> {
			if (!ORIGIN.containsBlock(x, z)) {
				return TerrainClass.PLAIN;
			}

			return z < ORIGIN.centerBlockZ() ? savageMountain() : mountain();
		});

		assertTrue(character.mountains());
		assertEquals(RIM / 2, character.savageBoundaryTiles());
		assertEquals(RIM - RIM / 2, character.attractiveness());
	}

	@Test
	void aDarkCornerDoesNotMakeARegionEvilButASeriousPartOfOneDoes() {
		assertEquals(RegionAlignment.NORMAL, RegionSurveyor.surveyOne(ORIGIN,
				(x, z) -> tileIndexZ(z) < RegionSurveyor.TILES_PER_EDGE / 8
						? aligned(RegionAlignment.EVIL)
						: TerrainClass.PLAIN).alignment());

		assertEquals(RegionAlignment.EVIL, RegionSurveyor.surveyOne(ORIGIN,
				(x, z) -> tileIndexZ(z) < RegionSurveyor.TILES_PER_EDGE / 4
						? aligned(RegionAlignment.EVIL)
						: TerrainClass.PLAIN).alignment());
	}

	@Test
	void aRegionEquallyGoodAndEvilIsNeither() {
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN,
				(x, z) -> aligned(z < ORIGIN.centerBlockZ()
						? RegionAlignment.EVIL
						: RegionAlignment.GOOD));

		assertEquals(RegionAlignment.NORMAL, character.alignment());
	}

	@Test
	void theApronIsReadForAdjacencyAndCountedForNothing() {
		// Every apron column is savage, evil and mountainous; none of it is inside the region, so
		// none of it may appear in any count.
		RegionCharacter character = RegionSurveyor.surveyOne(ORIGIN,
				(x, z) -> ORIGIN.containsBlock(x, z)
						? TerrainClass.PLAIN
						: new TerrainClass(true, true, true, RegionAlignment.EVIL));

		assertEquals(TILES, character.size());
		assertEquals(0, character.savageTiles());
		assertFalse(character.mountains());
		assertEquals(RegionAlignment.NORMAL, character.alignment());
	}

	@Test
	void everyRegionOfTheExtentIsMeasured() {
		CivilizedExtent extent = new CivilizedExtent(1,
				Set.of(ORIGIN, new RegionPos(1, 0), new RegionPos(0, 1)));

		RegionSurvey survey = RegionSurveyor.survey(extent, (x, z) -> TerrainClass.PLAIN);

		assertEquals(extent.size(), survey.measured());

		for (RegionPos region : extent.ordered()) {
			assertEquals(TILES, survey.characterOf(region).size());
		}
	}

	/**
	 * A survey that could decline to answer would put region selection's optional back, and F1.2
	 * established that a region is unattractive rather than ineligible.
	 */
	@Test
	void aProbeThatAnswersNothingIsARefusalRatherThanAnEmptyRegion() {
		assertThrows(IllegalStateException.class,
				() -> RegionSurveyor.surveyOne(ORIGIN, (x, z) -> null));
	}

	/**
	 * Every term but land is counted out of the habitable area, so a water column carrying one would
	 * be counted into an area it is not part of — and {@code RegionCharacter}'s subset checks would
	 * only notice once the totals happened to cross.
	 */
	@Test
	void waterCannotBeMountainousSavageOrAligned() {
		assertThrows(IllegalArgumentException.class,
				() -> new TerrainClass(false, true, false, RegionAlignment.NORMAL));
		assertThrows(IllegalArgumentException.class,
				() -> new TerrainClass(false, false, true, RegionAlignment.NORMAL));
		assertThrows(IllegalArgumentException.class,
				() -> new TerrainClass(false, false, false, RegionAlignment.EVIL));
	}

	private static int tileIndexZ(int blockZ) {
		return (blockZ - ORIGIN.minBlockZ()) / RegionSurveyor.TILE_BLOCKS;
	}

	private static TerrainClass mountain() {
		return new TerrainClass(true, true, false, RegionAlignment.NORMAL);
	}

	private static TerrainClass savage() {
		return new TerrainClass(true, false, true, RegionAlignment.NORMAL);
	}

	private static TerrainClass savageMountain() {
		return new TerrainClass(true, true, true, RegionAlignment.NORMAL);
	}

	private static TerrainClass aligned(RegionAlignment alignment) {
		return new TerrainClass(true, false, false, alignment);
	}
}
