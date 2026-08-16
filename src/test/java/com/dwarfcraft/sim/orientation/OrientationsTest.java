package com.dwarfcraft.sim.orientation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.orientation.OrientationOdds.Split;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * <b>C1's done criterion.</b> The same figure gives the same orientation every time it is asked,
 * the distribution comes from race data, and a race declaring none gets the documented default.
 *
 * <p>"Across saves" is asserted structurally rather than by round-tripping a world: there is no way
 * to write one down. {@link #nothingSerialisesAnOrientation} is that guard — an orientation has no
 * codec and no persistence path, so a load cannot produce a stale one and the derivation is the
 * only answer there is.
 */
class OrientationsTest {
	private static final long SEED = 0x0DDF_00D5_1234_5678L;
	private static final RegionId REGION = RegionId.of(SEED, 4, -7);

	/** Enough figures for a 20k-sample distribution check to be tight without being slow. */
	private static final int POPULATION = 20_000;

	@Test
	void theSameFigureGivesTheSameOrientationEveryTimeItIsAsked() {
		for (int i = 0; i < 500; i++) {
			FigureId figure = FigureId.of(REGION, i);

			assertEquals(Orientations.derive(figure, OrientationOdds.DEFAULT),
					Orientations.derive(figure, OrientationOdds.DEFAULT),
					() -> figure + " answered differently on a second query");
		}
	}

	@Test
	void theWholeOrientationAgreesWithEachAxisAskedAlone() {
		// The marriage gate asks one axis; a figure sheet asks both. Two paths, one answer.
		for (int i = 0; i < 500; i++) {
			FigureId figure = FigureId.of(REGION, i);
			Orientation orientation = Orientations.derive(figure, OrientationOdds.DEFAULT);

			for (Attraction axis : Attraction.values()) {
				assertEquals(orientation.on(axis),
						Orientations.derive(figure, OrientationOdds.DEFAULT, axis),
						() -> figure + " disagrees with itself about " + axis);
			}
		}
	}

	@Test
	void theSameFigureInTwoWorldsIsTwoPeopleWithTwoAnswers() {
		// The world seed is inside the identity rather than a second parameter, and this is the
		// property that buys: region 4,-7 of one world and of another are different regions.
		RegionId elsewhere = RegionId.of(SEED + 1, 4, -7);
		int differing = 0;

		for (int i = 0; i < 500; i++) {
			if (!Orientations.derive(FigureId.of(REGION, i), OrientationOdds.DEFAULT)
					.equals(Orientations.derive(FigureId.of(elsewhere, i),
							OrientationOdds.DEFAULT))) {
				differing++;
			}
		}

		assertTrue(differing > 0, "two worlds produced identical orientations for 500 figures, "
				+ "which means the seed is not reaching the draw");
	}

	@Test
	void theDrawFollowsTheOddsTheRaceDeclares() {
		// Deliberately not the default, so a distribution that ignored its argument and used the
		// default would fail here rather than pass by coincidence.
		OrientationOdds odds =
				new OrientationOdds(new Split(50, 30, 20), new Split(10, 10, 80));

		for (Attraction axis : Attraction.values()) {
			Map<Interest, Integer> counts = census(odds, axis);
			Split split = odds.on(axis);

			for (Interest interest : Interest.values()) {
				double wanted = (double) split.weight(interest) / split.total();
				double got = (double) counts.getOrDefault(interest, 0) / POPULATION;

				assertTrue(Math.abs(got - wanted) < 0.02, () -> axis + " " + interest + " came out "
						+ got + " against a declared " + wanted + " over " + POPULATION);
			}
		}
	}

	@Test
	void aZeroWeightIsNeverDrawnAndASoleWeightAlwaysIs() {
		OrientationOdds none = new OrientationOdds(new Split(1, 0, 0), new Split(0, 0, 7));

		assertEquals(Map.of(Interest.UNINTERESTED, POPULATION), census(none, Attraction.SAME_SEX));
		assertEquals(Map.of(Interest.MARRY, POPULATION), census(none, Attraction.OTHER_SEX));
	}

	@Test
	void theTwoAxesAreDrawnIndependently() {
		// A people is not split into two camps by a branch somewhere. Under the default odds the
		// world contains figures who could marry on both axes and figures who could marry on
		// neither, and no code names either case.
		boolean both = false;
		boolean neither = false;

		for (int i = 0; i < POPULATION; i++) {
			Orientation orientation = Orientations.derive(FigureId.of(REGION, i),
					OrientationOdds.DEFAULT);

			both |= orientation.marries(Attraction.SAME_SEX)
					&& orientation.marries(Attraction.OTHER_SEX);
			neither |= !orientation.marries(Attraction.SAME_SEX)
					&& !orientation.marries(Attraction.OTHER_SEX);
		}

		assertTrue(both, "nobody in " + POPULATION + " could marry on both axes");
		assertTrue(neither, "nobody in " + POPULATION + " could marry on neither axis");
	}

	@Test
	void onlyTheMarryBucketOpensAMarriage() {
		// The births design's correction: DF's romance-inclusive branch is dead code, so a figure
		// who takes lovers on an axis is not a candidate on it.
		assertTrue(Interest.MARRY.marries());
		assertTrue(Interest.MARRY.romances());
		assertTrue(Interest.ROMANCE.romances());

		assertFalse(Interest.ROMANCE.marries());
		assertFalse(Interest.UNINTERESTED.romances());
		assertFalse(Interest.UNINTERESTED.marries());
	}

	@Test
	void aSplitWithNoWeightInItIsRefused() {
		// It describes no members of the people, so there is no answer to draw for a figure of one.
		assertThrows(IllegalArgumentException.class, () -> new Split(0, 0, 0));
		assertThrows(IllegalArgumentException.class, () -> new Split(-1, 0, 100));
	}

	@Test
	void nothingSerialisesAnOrientation() {
		// The guard behind "the same answer across saves": a derived orientation has no way onto
		// disk, so no load can produce one that disagrees with the derivation. Built from the class
		// names, so renaming either renames the pattern with it.
		Pattern persisted = Pattern.compile("Codec\\s*<\\s*" + Orientation.class.getSimpleName()
				+ "\\s*>|" + Orientations.class.getSimpleName() + "\\s*\\.\\s*derive[^;]*\\.\\s*"
				+ "(encode|save|write)");
		Set<String> offenders = SourceScan.filesMatching(persisted);

		assertEquals(Set.of(), offenders, "an orientation is being written down; it is derived from "
				+ "identity and a stored copy is a second answer that can disagree with it");
	}

	@Test
	void theOddsAreTheOnlyThingTheDerivationReads() {
		// Two figures of two peoples with the same odds get the same answer: race is an input only
		// through its distribution, so a people is not secretly hashed into the draw.
		OrientationOdds odds = new OrientationOdds(new Split(1, 1, 1), new Split(3, 2, 1));

		for (int i = 0; i < 200; i++) {
			FigureId figure = FigureId.of(REGION, i);

			assertEquals(Orientations.derive(figure, odds),
					Orientations.derive(figure, new OrientationOdds(new Split(1, 1, 1),
							new Split(3, 2, 1))));
		}
	}

	@Test
	void editingAPeoplesOddsRedrawsIt() {
		// Stated because it is the accepted cost of orientation being datapack content: a pack that
		// changes a race's distribution changes who its members are attracted to. Marriages already
		// in the ledger are links and are not re-validated, so the past does not move.
		OrientationOdds mostly = new OrientationOdds(new Split(100, 0, 0), new Split(100, 0, 0));
		OrientationOdds inverted = new OrientationOdds(new Split(0, 0, 100), new Split(0, 0, 100));

		FigureId figure = FigureId.of(REGION, 11);

		assertNotEquals(Orientations.derive(figure, mostly), Orientations.derive(figure, inverted));
	}

	private static Map<Interest, Integer> census(OrientationOdds odds, Attraction axis) {
		Map<Interest, Integer> counts = new EnumMap<>(Interest.class);

		for (int i = 0; i < POPULATION; i++) {
			counts.merge(Orientations.derive(FigureId.of(REGION, i), odds, axis), 1, Integer::sum);
		}

		return counts;
	}
}
