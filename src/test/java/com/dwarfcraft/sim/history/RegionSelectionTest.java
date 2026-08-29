package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.region.RegionAlignment;
import com.dwarfcraft.sim.region.RegionCharacter;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * F2.2's score: DF's four lines of region selection, each asserted where it can be told apart from
 * the other three (§59.1).
 *
 * <p>The four are a base term that swaps arms for mountains, a shift per resident, an override for a
 * virgin aligned region, and a uniform tie-break. They are tested against a hand-written survey
 * rather than a generated one, because the arithmetic and the terrain are separable and a test that
 * needed a world to see the mountain arm could not state what the mountain arm is.
 *
 * <p><b>Written when no running world was surveyed at all, and that is no longer true.</b> F2.2 built
 * these four terms around a {@link RegionSurvey#UNSURVEYED} the founding handed in, which left three
 * of them unreachable outside this file; F2.10 gave the world a survey, so the mountain arm and the
 * override now fire in a generated world too. What stays here is the statement of the mechanism, and
 * {@link #anUnsurveyedWorldScoresFlatAndSpreadsOnlyByCrowding} keeps the flat case honest for the
 * callers that still pass no terrain — which is now the tests and nothing else.
 */
class RegionSelectionTest {
	private static final RegionPos NORTH = new RegionPos(0, -1);
	private static final RegionPos SOUTH = new RegionPos(0, 1);
	private static final RegionPos ORIGIN = new RegionPos(0, 0);

	/**
	 * The base term is the area less the savage part of it, and a savage region is worth less than a
	 * quiet one of the same size by exactly the count of its savage tiles.
	 */
	@Test
	void anOrdinaryRegionIsWorthItsAreaLessItsSavagery() {
		CivSeats seats = seatsOver(Map.of(
				NORTH, region(false, 900, 0, 120, 0, RegionAlignment.NORMAL),
				SOUTH, region(false, 900, 250, 120, 0, RegionAlignment.NORMAL)));

		assertEquals(900, seats.score(NORTH, RegionAlignment.NORMAL));
		assertEquals(650, seats.score(SOUTH, RegionAlignment.NORMAL));
	}

	/**
	 * <b>The mountain arm replaces the area arm rather than adding to it.</b> Two regions of identical
	 * area and identical edge score differently on the type alone, and the mountain one scores its
	 * edge — so the bulk of a massif is worth nothing and a range is chosen for where it stops.
	 *
	 * <p>The numbers are chosen so the two arms cannot be confused for one another: a sum would be
	 * 1020, the area alone 900, the edge alone 120.
	 */
	@Test
	void aMountainRegionIsWorthItsEdgeAndNotItsArea() {
		CivSeats seats = seatsOver(Map.of(
				NORTH, region(true, 900, 0, 120, 0, RegionAlignment.NORMAL),
				SOUTH, region(false, 900, 0, 120, 0, RegionAlignment.NORMAL)));

		assertEquals(120, seats.score(NORTH, RegionAlignment.NORMAL));
		assertEquals(900, seats.score(SOUTH, RegionAlignment.NORMAL));
	}

	/** And the savage subtraction on that arm comes off the edge, not off the area. */
	@Test
	void aMountainRegionSubtractsTheSavagePartOfItsEdge() {
		CivSeats seats = seatsOver(Map.of(
				NORTH, region(true, 900, 400, 120, 30, RegionAlignment.NORMAL)));

		assertEquals(90, seats.score(NORTH, RegionAlignment.NORMAL));
	}

	/**
	 * One resident quarters a region, two sixteenth it. This is the entire spreading mechanism, and
	 * it is a penalty rather than an exclusion — a region with residents still scores.
	 */
	@Test
	void eachResidentQuartersARegion() {
		CivSeats seats = seatsOver(Map.of(
				NORTH, region(false, 1024, 0, 64, 0, RegionAlignment.NORMAL),
				SOUTH, region(false, 1, 0, 1, 0, RegionAlignment.NORMAL)));

		RandomSource random = RandomSource.create(1L);

		assertEquals(1024, seats.score(NORTH, RegionAlignment.NORMAL));

		assertEquals(NORTH, seats.take(RegionAlignment.NORMAL, random));
		assertEquals(256, seats.score(NORTH, RegionAlignment.NORMAL));

		assertEquals(NORTH, seats.take(RegionAlignment.NORMAL, random));
		assertEquals(64, seats.score(NORTH, RegionAlignment.NORMAL));
	}

	/**
	 * <b>A crowd deep enough reaches zero and stays there.</b> The shift saturates rather than
	 * wrapping: Java takes a shift count modulo 32, so the sixteenth resident would otherwise hand a
	 * region its whole score back and make the most crowded place in the world the most attractive
	 * one.
	 */
	@Test
	void aRegionQuarteredPastTheEndOfAnIntReachesZeroRatherThanWrapping() {
		CivSeats seats = seatsOver(Map.of(NORTH, region(false, Integer.MAX_VALUE, 0,
				Integer.MAX_VALUE, 0, RegionAlignment.NORMAL)));

		RandomSource random = RandomSource.create(2L);

		for (int resident = 0; resident < 40; resident++) {
			assertTrue(seats.score(NORTH, RegionAlignment.NORMAL) >= 0,
					"a region quartered " + resident + " times scores below nothing");
			seats.take(RegionAlignment.NORMAL, random);
		}

		assertEquals(0, seats.score(NORTH, RegionAlignment.NORMAL));
	}

	/**
	 * The override: a virgin evil region is worth the whole of DF's {@code +100000} to an evil people,
	 * which outranks any ordinary region however large.
	 */
	@Test
	void aVirginEvilRegionOverridesEveryOrdinaryRegionForAnEvilPeople() {
		CivSeats seats = seatsOver(Map.of(
				NORTH, region(false, 100, 0, 40, 0, RegionAlignment.EVIL),
				SOUTH, region(false, 9000, 0, 400, 0, RegionAlignment.NORMAL)));

		assertEquals(100 + CivSeats.VIRGIN_ALIGNMENT_OVERRIDE,
				seats.score(NORTH, RegionAlignment.EVIL));
		assertEquals(9000, seats.score(SOUTH, RegionAlignment.EVIL));

		assertEquals(NORTH, seats.take(RegionAlignment.EVIL, RandomSource.create(3L)));
	}

	/**
	 * <b>And it self-exhausts.</b> Gated on the region having taken nobody, so the second evil
	 * civilization looking at the same waste sees a quartered ordinary score and goes elsewhere. There
	 * is no flag cleared and no bookkeeping anywhere: the counter the shift reads is the counter the
	 * gate reads.
	 */
	@Test
	void theVirginOverrideFiresOnceAndThenStopsMattering() {
		CivSeats seats = seatsOver(Map.of(
				NORTH, region(false, 100, 0, 40, 0, RegionAlignment.EVIL),
				SOUTH, region(false, 9000, 0, 400, 0, RegionAlignment.NORMAL)));

		RandomSource random = RandomSource.create(4L);

		assertEquals(NORTH, seats.take(RegionAlignment.EVIL, random));

		assertEquals(25, seats.score(NORTH, RegionAlignment.EVIL));
		assertEquals(SOUTH, seats.take(RegionAlignment.EVIL, random));
	}

	/**
	 * The match is on the alignment and not on there being one. An ordinary people takes nothing from
	 * an evil waste, and two unaligned parties do not agree their way into a bonus.
	 */
	@Test
	void anUnalignedFounderEarnsNoOverrideAnywhere() {
		CivSeats seats = seatsOver(Map.of(
				NORTH, region(false, 100, 0, 40, 0, RegionAlignment.EVIL),
				SOUTH, region(false, 100, 0, 40, 0, RegionAlignment.NORMAL)));

		assertEquals(100, seats.score(NORTH, RegionAlignment.NORMAL));
		assertEquals(100, seats.score(SOUTH, RegionAlignment.NORMAL));
		assertEquals(100, seats.score(SOUTH, RegionAlignment.EVIL));
	}

	/** And a good region is no more use to an evil people than an ordinary one is. */
	@Test
	void theOverrideNeedsTheAlignmentsToAgree() {
		CivSeats seats = seatsOver(Map.of(
				NORTH, region(false, 100, 0, 40, 0, RegionAlignment.GOOD)));

		assertEquals(100, seats.score(NORTH, RegionAlignment.EVIL));
		assertEquals(100 + CivSeats.VIRGIN_ALIGNMENT_OVERRIDE,
				seats.score(NORTH, RegionAlignment.GOOD));
	}

	/**
	 * <b>Ties break uniformly, and every region that ties is in the draw.</b> Written as a
	 * distribution over a flat world rather than as a single draw, because a loop that kept only the
	 * first or only the last tie would pass any assertion about one call.
	 */
	@Test
	void everyTiedRegionIsReachableAndTheDrawIsUniform() {
		Map<RegionPos, RegionCharacter> flat = new LinkedHashMap<>();

		for (int x = -2; x <= 2; x++) {
			flat.put(new RegionPos(x, 0), region(false, 500, 0, 80, 0, RegionAlignment.NORMAL));
		}

		Map<RegionPos, Integer> drawn = new HashMap<>();
		RandomSource random = RandomSource.create(5L);

		for (int trial = 0; trial < 5_000; trial++) {
			CivSeats seats = CivSeats.over(extentOf(flat.keySet()), RegionSurvey.of(flat));
			drawn.merge(seats.take(RegionAlignment.NORMAL, random), 1, Integer::sum);
		}

		assertEquals(flat.size(), drawn.size(), "a tied region was never drawn: " + drawn);

		drawn.forEach((region, count) -> assertTrue(count > 700 && count < 1300,
				region + " took " + count + " of 5000 uniform draws over 5 tied regions"));
	}

	/** A region that outscores the field is taken every time, and no draw makes it lose. */
	@Test
	void aNewBestClearsTheTiesItBeat() {
		Map<RegionPos, RegionCharacter> world = new LinkedHashMap<>();
		world.put(NORTH, region(false, 500, 0, 80, 0, RegionAlignment.NORMAL));
		world.put(ORIGIN, region(false, 501, 0, 80, 0, RegionAlignment.NORMAL));
		world.put(SOUTH, region(false, 500, 0, 80, 0, RegionAlignment.NORMAL));

		for (int trial = 0; trial < 200; trial++) {
			CivSeats seats = CivSeats.over(extentOf(world.keySet()), RegionSurvey.of(world));
			assertEquals(ORIGIN, seats.take(RegionAlignment.NORMAL, RandomSource.create(trial)));
		}
	}

	/**
	 * <b>A losing region is erased, and a retry therefore picks a different one.</b> Re-scoring alone
	 * would return the same answer and spin on one place, which is why the failure removes rather than
	 * penalises.
	 */
	@Test
	void anErasedRegionIsNeverChosenAgain() {
		Map<RegionPos, RegionCharacter> world = new LinkedHashMap<>();
		world.put(NORTH, region(false, 900, 0, 80, 0, RegionAlignment.NORMAL));
		world.put(SOUTH, region(false, 100, 0, 80, 0, RegionAlignment.NORMAL));

		CivSeats seats = CivSeats.over(extentOf(world.keySet()), RegionSurvey.of(world));
		RandomSource random = RandomSource.create(6L);

		assertEquals(NORTH, seats.take(RegionAlignment.NORMAL, random));
		seats.erase(NORTH);

		assertEquals(1, seats.remaining());
		assertEquals(2, seats.capacity(), "an erasure is a fact about one attempt, not about a world");

		for (int trial = 0; trial < 50; trial++) {
			assertEquals(SOUTH, seats.take(RegionAlignment.NORMAL, random));
		}
	}

	/**
	 * The residents go with it. {@link CivSeats#take} records before the caller knows the ground
	 * worked out, so an erasure that left the count behind would make {@code civs_received} a count of
	 * attempts — and a re-surveyed world would find the region already crowded by a civilization that
	 * was never founded.
	 */
	@Test
	void erasingARegionForgetsTheResidentItNeverGot() {
		Map<RegionPos, RegionCharacter> world = new LinkedHashMap<>();
		world.put(NORTH, region(false, 900, 0, 80, 0, RegionAlignment.NORMAL));
		world.put(SOUTH, region(false, 100, 0, 80, 0, RegionAlignment.NORMAL));

		CivSeats seats = CivSeats.over(extentOf(world.keySet()), RegionSurvey.of(world));

		seats.take(RegionAlignment.NORMAL, RandomSource.create(7L));
		assertEquals(1, seats.seated(NORTH));

		seats.erase(NORTH);
		assertEquals(0, seats.seated(NORTH));
	}

	/**
	 * <b>The last region cannot be erased.</b> Region selection is total by construction, and an empty
	 * pool would put back the one failure F1.2 removed — a world that cannot seat a civilization for
	 * want of somewhere to put it. A founding that has refused every region has a defect in whatever
	 * is refusing them, and it fails saying so.
	 */
	@Test
	void erasingTheLastRegionIsRefused() {
		CivSeats seats = seatsOver(Map.of(ORIGIN, region(false, 100, 0, 40, 0,
				RegionAlignment.NORMAL)));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> seats.erase(ORIGIN));

		assertTrue(refused.getMessage().contains("last region"), refused.getMessage());
	}

	/**
	 * A world nothing measured: the base term is uniform, the mountain arm and the override are
	 * unreachable, and the shift is the whole of the observable spread.
	 *
	 * <p>No longer what the founding hands in — F2.10 surveys the world — but still what {@link
	 * RegionSurvey#UNSURVEYED} means, and still what a caller with no terrain gets. Kept because the
	 * stand-in is a value other code may be handed, and a value nothing asserts is a value that can
	 * quietly stop behaving.
	 */
	@Test
	void anUnsurveyedWorldScoresFlatAndSpreadsOnlyByCrowding() {
		Set<RegionPos> regions = Set.of(NORTH, ORIGIN, SOUTH);
		CivSeats seats = CivSeats.over(extentOf(regions), RegionSurvey.UNSURVEYED);

		for (RegionPos region : regions) {
			assertEquals(RegionCharacter.UNSURVEYED_SIZE, seats.score(region, RegionAlignment.NORMAL));
			assertEquals(RegionCharacter.UNSURVEYED_SIZE, seats.score(region, RegionAlignment.EVIL));
		}

		RegionPos first = seats.take(RegionAlignment.NORMAL, RandomSource.create(8L));

		assertEquals(RegionCharacter.UNSURVEYED_SIZE / 4, seats.score(first, RegionAlignment.NORMAL));
	}

	/**
	 * The unsurveyed base answers to three things at once: it must be small enough that the override
	 * still overrides, large enough that a handful of residents can be told apart, and — since F2.10
	 * — equal to what the survey produces for a full region, because a stand-in on a different scale
	 * from the measurements it stands in for is not standing in for them.
	 *
	 * <p>The third of those is the one that moved the number, from {@code 4096} down to the survey's
	 * own {@code 256}, and it cost two of the six resident depths. Four is still more than any shipped
	 * density puts in one region, and the first two assertions are what would catch a resolution
	 * change that spent the rest of them.
	 */
	@Test
	void theUnsurveyedBaseLeavesTheOverrideOverridingAndTheShiftRoomToWork() {
		assertTrue(RegionCharacter.UNSURVEYED_SIZE < CivSeats.VIRGIN_ALIGNMENT_OVERRIDE / 8,
				"an unsurveyed region outweighs the override, which stops being one");
		assertTrue(RegionCharacter.UNSURVEYED_SIZE >>> (2 * 3) > 0,
				"four residents cannot be told apart in an unsurveyed region");
	}

	/** A survey may not measure a region into a negative score, whichever count is the wrong one. */
	@Test
	void aSurveyCannotCountMoreSavageryThanRegion() {
		assertThrows(IllegalArgumentException.class,
				() -> region(false, 100, 101, 40, 0, RegionAlignment.NORMAL));
		assertThrows(IllegalArgumentException.class,
				() -> region(true, 100, 0, 40, 41, RegionAlignment.NORMAL));
		assertThrows(IllegalArgumentException.class,
				() -> region(false, -1, 0, 0, 0, RegionAlignment.NORMAL));
		assertThrows(IllegalArgumentException.class,
				() -> region(false, 100, 0, 101, 0, RegionAlignment.NORMAL));
	}

	/** An unmeasured region is unsurveyed rather than absent: scoring is total over the extent. */
	@Test
	void aSurveyThatMissedARegionStillScoresIt() {
		CivSeats seats = CivSeats.over(extentOf(Set.of(NORTH, SOUTH)),
				RegionSurvey.of(Map.of(NORTH, region(false, 12, 0, 4, 0, RegionAlignment.NORMAL))));

		assertEquals(12, seats.score(NORTH, RegionAlignment.NORMAL));
		assertEquals(RegionCharacter.UNSURVEYED_SIZE, seats.score(SOUTH, RegionAlignment.NORMAL));
		assertNotEquals(0, seats.score(SOUTH, RegionAlignment.NORMAL));
	}

	private static RegionCharacter region(boolean mountains, int size, int savage, int boundary,
			int savageBoundary, RegionAlignment alignment) {
		return new RegionCharacter(mountains, size, savage, boundary, savageBoundary, alignment);
	}

	private static CivSeats seatsOver(Map<RegionPos, RegionCharacter> world) {
		return CivSeats.over(extentOf(world.keySet()), RegionSurvey.of(world));
	}

	private static CivilizedExtent extentOf(Set<RegionPos> regions) {
		return new CivilizedExtent(4, new HashSet<>(regions));
	}
}
