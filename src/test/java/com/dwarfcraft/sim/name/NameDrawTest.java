package com.dwarfcraft.sim.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.lexicon.Palette;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * <b>Names N5 — the draw.</b> The shape selector, the gates inside the descriptive form, and the pool
 * rule's complement.
 *
 * <p><b>Nothing here waits for a rare case.</b> §S10.12 is the argument: the inner adjective lands in
 * about one name in two hundred and the prefix in one in a hundred, so a suite that composed names
 * and looked would see neither in a normal run and be green whether the gates work or not. The rates
 * are asserted over a large seeded sample where a rate is the claim, and the individual cases are
 * constructed outright where the behaviour is.
 */
class NameDrawTest {
	private static final NameGrammar SHIPPED = ShippedNameTypes.load();

	/** Enough for a 1/3 rate to land within a percentage point, and it runs in well under a second. */
	private static final int SAMPLE = 200_000;

	/**
	 * Every shipped row, at its own rates. Read off {@link NameType}'s three derived outcomes rather
	 * than restated per row, so this holds for any row a pack writes and does not have to be edited
	 * when one is retuned — N4's test asserts the partition, and this asserts the selector honours it.
	 */
	@Test
	void aSeededRunProducesEachShapeAtItsRowsRate() {
		for (Identifier type : SHIPPED.types()) {
			assertRates(type.toString(), SHIPPED.of(type));
		}
	}

	/**
	 * <b>Every shipped row is symmetric or degenerate, and a pack may write neither.</b> Class B is a
	 * third each way and classes A and C never reach the middle branch, so the five rows above
	 * exercise one interior case and it is the one where all three outcomes are equal. §S10.7's algebra
	 * admits any two marginals reaching 1, so the row asserted here is one a pack could author and
	 * the shipped set happens not to contain.
	 *
	 * <p><i>Recorded from mutating this:</i> swapping which arm the middle band returns is an
	 * <b>equivalent mutation</b> — it reorders two bands of an interval and leaves all three rates
	 * exactly where they were, on this row as much as on the shipped ones. There is no test that
	 * distinguishes it because there is no behaviour that does. What asymmetry does buy is the band's
	 * <em>width</em>: a rate read out of the wrong accessor is invisible where the three are equal.
	 */
	@Test
	void anAsymmetricRowDistinguishesTheArms() {
		assertRates("a hand-built row", new NameType(0.9, 0.5));
		assertRates("its mirror", new NameType(0.5, 0.9));
	}

	/**
	 * The degenerate corners are the same draw, not a skipped one (§S10.7). A class-A row that returned
	 * early without touching the stream would make every later slot in the name depend on the row's
	 * rates, so retuning one row would silently rename everything of every other kind.
	 */
	@Test
	void theSelectorTakesOneDrawWhateverTheRowSays() {
		for (Identifier type : SHIPPED.types()) {
			RandomSource selected = RandomSource.create(5);
			NameShape.select(SHIPPED.of(type), selected);

			RandomSource oneDraw = RandomSource.create(5);
			oneDraw.nextDouble();

			assertEquals(oneDraw.nextLong(), selected.nextLong(),
					type + " did not take exactly one value from the stream");
		}
	}

	/**
	 * <b>§S10.8, the property that survives cultures landing.</b> The adjective's table is the
	 * complement of the head noun's, computed from the noun's coin — and this is asserted as a
	 * computation because it cannot be asserted as an output: no culture supplies a palette set, both
	 * production callers pass the unrestricted one, and an unrestricted palette's two tables are both
	 * the whole lexicon. A test that composed names and checked which pool the adjective came from
	 * would be green today whichever way the rule was written.
	 */
	@Test
	void theAdjectivesTableIsTheComplementOfTheNouns() {
		assertEquals(Palette.SUBSELECT_TABLE,
				new FullForm(Palette.SELECT_TABLE, true, false, false, 0).adjectiveTable());
		assertEquals(Palette.SELECT_TABLE,
				new FullForm(Palette.SUBSELECT_TABLE, true, false, false, 0).adjectiveTable());
	}

	/**
	 * The other half of "computed rather than rolled": there is nowhere for a rolled value to be
	 * kept, and no draw is taken that would produce one. The second is the mutation this catches —
	 * a coin flipped for the adjective's table would advance the stream by one, and every slot drawn
	 * after it in the same name would move.
	 */
	@Test
	void noCoinIsTakenForTheAdjectivesTable() {
		assertEquals(List.of("nounTable", "adjective", "secondAdjective", "prefix", "ofTable"),
				Arrays.stream(FullForm.class.getRecordComponents()).map(RecordComponent::getName).toList(),
				"the gates carry a table the pool rule computes; a stored one is a rolled one waiting "
						+ "to happen (§S10.8)");

		for (long seed = 0; seed < 200; seed++) {
			RandomSource drawn = RandomSource.create(seed);
			FullForm.draw(drawn);

			RandomSource expected = RandomSource.create(seed);
			expected.nextInt(Palette.TABLES);

			// The gate for the inner adjective sits inside the block, so it is only rolled for once
			// there is an outer one (§S10.14) — which is what makes the headline 1% conditional.
			if (expected.nextDouble() < NameRates.ADJECTIVE) {
				expected.nextDouble();
			}

			expected.nextDouble();
			expected.nextInt(Palette.TABLES);

			assertEquals(expected.nextLong(), drawn.nextLong(),
					"seed " + seed + ": the draw took a coin the pool rule does not need");
		}
	}

	/** §S10.8: flat, and not a complement of anything. */
	@Test
	void theInnerAdjectiveIsAlwaysTableOne() {
		assertEquals(Palette.SUBSELECT_TABLE, FullForm.SECOND_ADJECTIVE_TABLE);
	}

	/**
	 * <b>§S10.14's one survivor.</b> Collapsing DF's nested selector into one weighted draw loses
	 * nothing except the "both" arm's fresh coin for the of-phrase table, which is a real effect on
	 * output — so it stays its own draw, and all four pairings occur. Tying it to the noun's coin, or
	 * to the complement, would halve them.
	 */
	@Test
	void theOfPhraseKeepsItsOwnCoin() {
		Set<List<Integer>> pairings = new HashSet<>();
		RandomSource random = RandomSource.create(31);

		for (int i = 0; i < 500; i++) {
			FullForm gates = FullForm.draw(random);
			pairings.add(List.of(gates.nounTable(), gates.ofTable()));
		}

		assertEquals(4, pairings.size(),
				"the of-phrase table is not drawn independently of the head noun's: " + pairings);
	}

	/** §S10.12's ~50%, and §S10.14's one rate on both rare slots — conditional for the inner adjective. */
	@Test
	void theGatesFireAtTheirRates() {
		RandomSource random = RandomSource.create(101);
		int adjectives = 0;
		int inner = 0;
		int prefixes = 0;

		for (int i = 0; i < SAMPLE; i++) {
			FullForm gates = FullForm.draw(random);
			adjectives += gates.adjective() ? 1 : 0;
			inner += gates.secondAdjective() ? 1 : 0;
			prefixes += gates.prefix() ? 1 : 0;
		}

		assertRate("the outer adjective", NameRates.ADJECTIVE, adjectives / (double) SAMPLE, 0.01);
		assertRate("the prefix", NameRates.RARE_SLOT, prefixes / (double) SAMPLE, 0.002);

		// Two rolls compound: the second gate is reached only by a name that already has a first, so
		// unconditionally an adjective-capable name carries two about half as often as the gate says.
		assertRate("the inner adjective", NameRates.ADJECTIVE * NameRates.RARE_SLOT,
				inner / (double) SAMPLE, 0.002);
	}

	/**
	 * §S10.6: when only one adjective is drawn it takes the outer position. The two are distinguished
	 * by list position alone, so an inner one with nothing outside it is not a rare shape — it is the
	 * defect the ordering in §S10.11 would then be reordering.
	 */
	@Test
	void anInnerAdjectiveWithNoOuterOneIsUnrepresentable() {
		assertThrows(IllegalArgumentException.class,
				() -> new FullForm(Palette.SELECT_TABLE, false, true, false, 0));
	}

	/** There is no third table, and a caller computing one has lost the complement (§S10.8). */
	@Test
	void thereAreOnlyTwoTables() {
		assertThrows(IllegalArgumentException.class,
				() -> new FullForm(2, true, false, false, Palette.SELECT_TABLE));
		assertThrows(IllegalArgumentException.class,
				() -> new FullForm(Palette.SELECT_TABLE, true, false, false, -1));
	}

	/** Read off the row's three derived outcomes, so this holds for any row a pack can write. */
	private static void assertRates(String what, NameType row) {
		Map<NameShape, Integer> counts = shapes(row, RandomSource.create(20_260_814L));

		assertRate(what, NameShape.COMPOUND_ONLY, row.compoundOnly(), counts);
		assertRate(what, NameShape.BOTH, row.both(), counts);
		assertRate(what, NameShape.FULL_FORM_ONLY, row.fullFormOnly(), counts);
	}

	private static Map<NameShape, Integer> shapes(NameType row, RandomSource random) {
		Map<NameShape, Integer> counts = new EnumMap<>(NameShape.class);

		for (NameShape shape : NameShape.values()) {
			counts.put(shape, 0);
		}

		for (int i = 0; i < SAMPLE; i++) {
			counts.merge(NameShape.select(row, random), 1, Integer::sum);
		}

		return counts;
	}

	private static void assertRate(String what, NameShape shape, double expected,
			Map<NameShape, Integer> counts) {
		assertRate(what + " " + shape, expected, counts.get(shape) / (double) SAMPLE, 0.01);

		// A rate of exactly 0 or 1 is a corner of the same table (§S10.7), not an approximate one: a
		// class-A row that produced one full form in a hundred thousand names is a broken selector,
		// and a tolerance wide enough for sampling error would not see it.
		if (expected == 0 || expected == 1) {
			assertEquals((int) (expected * SAMPLE), (int) counts.get(shape),
					what + " " + shape + " is a degenerate corner and must be exact");
		}
	}

	private static void assertRate(String what, double expected, double actual, double tolerance) {
		assertTrue(Math.abs(actual - expected) <= tolerance,
				what + " landed at " + actual + ", expected " + expected + " ± " + tolerance);
	}
}
