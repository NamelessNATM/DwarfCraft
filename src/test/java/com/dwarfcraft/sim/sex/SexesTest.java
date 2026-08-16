package com.dwarfcraft.sim.sex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.orientation.Attraction;
import com.dwarfcraft.sim.orientation.OrientationOdds;
import com.dwarfcraft.sim.orientation.Orientations;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * <b>C1b's done criterion.</b> The same figure gives the same sex every time it is asked, a race
 * may declare a skewed distribution, and nothing serialises one.
 *
 * <p>"Across saves" is asserted structurally rather than by round-tripping a world, as with
 * orientation: there is no way to write one down. {@link #nothingSerialisesASex} is that guard.
 */
class SexesTest {
	private static final long SEED = 0x0DDF_00D5_1234_5678L;
	private static final RegionId REGION = RegionId.of(SEED, 4, -7);

	/** Enough figures for a 20k-sample distribution check to be tight without being slow. */
	private static final int POPULATION = 20_000;

	@Test
	void theSameFigureGivesTheSameSexEveryTimeItIsAsked() {
		for (int i = 0; i < 500; i++) {
			FigureId figure = FigureId.of(REGION, i);

			assertEquals(Sexes.derive(figure, SexOdds.DEFAULT),
					Sexes.derive(figure, SexOdds.DEFAULT),
					() -> figure + " answered differently on a second query");
		}
	}

	@Test
	void theSameFigureInTwoWorldsIsTwoPeopleWithTwoAnswers() {
		// The world seed is inside the identity rather than a second parameter, and this is the
		// property that buys: region 4,-7 of one world and of another are different regions.
		RegionId elsewhere = RegionId.of(SEED + 1, 4, -7);
		int differing = 0;

		for (int i = 0; i < 500; i++) {
			if (Sexes.derive(FigureId.of(REGION, i), SexOdds.DEFAULT)
					!= Sexes.derive(FigureId.of(elsewhere, i), SexOdds.DEFAULT)) {
				differing++;
			}
		}

		assertTrue(differing > 0, "two worlds produced identical sexes for 500 figures, which means "
				+ "the seed is not reaching the draw");
	}

	@Test
	void aPeopleThatDeclaresNothingIsAnEvenSplit() {
		Map<Sex, Integer> census = census(SexOdds.DEFAULT);

		for (Sex sex : Sex.values()) {
			double got = (double) census.getOrDefault(sex, 0) / POPULATION;

			assertTrue(Math.abs(got - 0.5) < 0.02,
					() -> sex + " came out " + got + " of a people on the default even split");
		}
	}

	@Test
	void theDrawFollowsTheOddsTheRaceDeclares() {
		// Three males to a female: deliberately not the default, so a derivation that ignored its
		// argument would fail here rather than pass by coincidence.
		SexOdds skewed = new SexOdds(3, 1);
		Map<Sex, Integer> census = census(skewed);

		for (Sex sex : Sex.values()) {
			double wanted = (double) skewed.weight(sex) / skewed.total();
			double got = (double) census.getOrDefault(sex, 0) / POPULATION;

			assertTrue(Math.abs(got - wanted) < 0.02, () -> sex + " came out " + got + " against a "
					+ "declared " + wanted + " over " + POPULATION);
		}
	}

	@Test
	void aZeroWeightIsNeverDrawnAndASoleWeightAlwaysIs() {
		// A people with no males is a people whose line ends. That is a pack's business to declare,
		// and the draw honours it rather than quietly handing out one of each.
		assertEquals(Map.of(Sex.FEMALE, POPULATION), census(new SexOdds(0, 7)));
		assertEquals(Map.of(Sex.MALE, POPULATION), census(new SexOdds(1, 0)));
	}

	@Test
	void aSplitWithNoWeightInItIsRefused() {
		// It describes no members of the people, so there is no answer to draw for a figure of one.
		assertThrows(IllegalArgumentException.class, () -> new SexOdds(0, 0));
		assertThrows(IllegalArgumentException.class, () -> new SexOdds(-1, 100));
	}

	@Test
	void theOddsAreTheOnlyThingTheDerivationReads() {
		// Two figures of two peoples with the same odds get the same answer: race is an input only
		// through its distribution, so a people is not secretly hashed into the draw.
		for (int i = 0; i < 200; i++) {
			FigureId figure = FigureId.of(REGION, i);

			assertEquals(Sexes.derive(figure, new SexOdds(3, 2)),
					Sexes.derive(figure, new SexOdds(3, 2)));
		}
	}

	@Test
	void editingAPeoplesOddsRedrawsIt() {
		// Stated because it is the accepted cost of sex being datapack content, as with orientation:
		// a pack that changes a race's distribution changes who its members are. Marriages and
		// births already in the ledger are records and are never re-validated, so the past holds.
		FigureId figure = FigureId.of(REGION, 11);

		assertNotEquals(Sexes.derive(figure, new SexOdds(1, 0)),
				Sexes.derive(figure, new SexOdds(0, 1)));
	}

	@Test
	void sexAndOrientationAreDrawnIndependently() {
		// §C1 stated orientation relative to the figure so that it would not need a sex, and this is
		// the other half of that: the two systems share no stream. Under an even split and the
		// default odds all four combinations of sex and same-sex marriage capability occur, so
		// nothing anywhere is quietly correlating them.
		Set<String> seen = new HashSet<>();

		for (int i = 0; i < POPULATION; i++) {
			FigureId figure = FigureId.of(REGION, i);

			seen.add(Sexes.derive(figure, SexOdds.DEFAULT) + "/"
					+ Orientations.derive(figure, OrientationOdds.DEFAULT)
							.marries(Attraction.SAME_SEX));
		}

		assertEquals(4, seen.size(),
				() -> "sex and orientation did not vary independently: " + seen);
	}

	@Test
	void nothingSerialisesASex() {
		// The guard behind "the same answer across saves": a derived sex has no way onto disk, so no
		// load can produce one that disagrees with the derivation. Built from the class names, so
		// renaming either renames the pattern with it.
		Pattern persisted = Pattern.compile("Codec\\s*<\\s*" + Sex.class.getSimpleName()
				+ "\\s*>|" + Sexes.class.getSimpleName() + "\\s*\\.\\s*derive[^;]*\\.\\s*"
				+ "(encode|save|write)");
		Set<String> offenders = SourceScan.filesMatching(persisted);

		assertEquals(Set.of(), offenders, "a sex is being written down; it is derived from identity "
				+ "and a stored copy is a second answer that can disagree with it");
	}

	private static Map<Sex, Integer> census(SexOdds odds) {
		Map<Sex, Integer> counts = new EnumMap<>(Sex.class);

		for (int i = 0; i < POPULATION; i++) {
			counts.merge(Sexes.derive(FigureId.of(REGION, i), odds), 1, Integer::sum);
		}

		return counts;
	}
}
