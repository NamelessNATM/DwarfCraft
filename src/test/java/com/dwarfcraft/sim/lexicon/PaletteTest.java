package com.dwarfcraft.sim.lexicon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

class PaletteTest {
	private static final Identifier FIRE = id("dwarfcraft:fire");
	private static final Identifier EARTH = id("dwarfcraft:earth");
	private static final Identifier WAR = id("dwarfcraft:war");
	private static final Identifier NOWHERE = id("dwarfcraft:nowhere");

	/**
	 * ember: fire       cinder: fire, war
	 * granite: earth    basalt: earth, war
	 */
	private static final Lexicon LEXICON = lexicon(
			Map.of("ember", List.of(FIRE),
					"cinder", List.of(FIRE, WAR),
					"granite", List.of(EARTH),
					"basalt", List.of(EARTH, WAR)));

	@Test
	void unspecifiedPaletteIsTheWholeLexicon() {
		assertEquals(LEXICON.concepts(), Palette.UNRESTRICTED.candidates(LEXICON));
		assertFalse(Palette.UNRESTRICTED.resolve(LEXICON).widened(),
				"drawing from everything is the defined meaning of an unspecified palette, "
						+ "not a recovery from a broken one");
	}

	@Test
	void unspecifiedSlotInAPaletteSetIsTheWholeLexicon() {
		PaletteSet culture = new PaletteSet(
				Map.of(id("dwarfcraft:front_compound"), new Palette(List.of(FIRE), List.of(), List.of())));

		assertSame(Palette.UNRESTRICTED, culture.forSlot(id("dwarfcraft:of_x")));
		assertEquals(LEXICON.concepts(), culture.forSlot(id("dwarfcraft:of_x")).candidates(LEXICON));
		assertEquals(concepts("cinder", "ember"),
				culture.forSlot(id("dwarfcraft:front_compound")).candidates(LEXICON));
	}

	/**
	 * <b>§S10.8 — the two tables.</b> Table 0 is the select groups, table 1 the subselect groups,
	 * each widening to the whole lexicon where the palette declares none, and the cull subtracted
	 * from both. Table 1 is deliberately <em>not</em> the intersection {@link Palette#resolve(Lexicon)}
	 * builds: the pool rule forces the head noun and its adjective to opposite tables, and a table
	 * that is a narrowing of the other cannot be an opposite.
	 */
	@Test
	void theTwoTablesAreIndependentReadingsOfTheSamePalette() {
		Palette palette = new Palette(List.of(FIRE), List.of(EARTH), List.of());

		assertEquals(concepts("cinder", "ember"), palette.candidates(LEXICON, Palette.SELECT_TABLE));
		assertEquals(concepts("basalt", "granite"), palette.candidates(LEXICON, Palette.SUBSELECT_TABLE));

		// The one-table reading of the same palette is the intersection, which is empty here and
		// therefore widens. Two readings, two answers, and the pool rule needs the second.
		assertEquals(concepts("cinder", "ember"), palette.candidates(LEXICON));
		assertTrue(palette.resolve(LEXICON).widenings().contains(Palette.Widening.SUBSELECT));
	}

	/** The cull applies to both, so a culture cannot smuggle a word back in through the complement. */
	@Test
	void theCullIsSubtractedFromBothTables() {
		Palette palette = new Palette(List.of(), List.of(), List.of(WAR));

		assertEquals(concepts("ember", "granite"), palette.candidates(LEXICON, Palette.SELECT_TABLE));
		assertEquals(concepts("ember", "granite"), palette.candidates(LEXICON, Palette.SUBSELECT_TABLE));
	}

	/**
	 * §S10.8's "no observable effect today": no culture supplies a palette set, so both production
	 * callers pass the unrestricted one and the complement of either table is the other. This is why
	 * the pool rule is asserted as a computation and not as an output.
	 */
	@Test
	void anUnrestrictedPalettesTwoTablesAreTheSameLexicon() {
		assertEquals(LEXICON.concepts(), Palette.UNRESTRICTED.candidates(LEXICON, Palette.SELECT_TABLE));
		assertEquals(LEXICON.concepts(),
				Palette.UNRESTRICTED.candidates(LEXICON, Palette.SUBSELECT_TABLE));
	}

	@Test
	void aTableThatIsNeitherOfTheTwoThrows() {
		assertThrows(IllegalArgumentException.class,
				() -> Palette.UNRESTRICTED.candidates(LEXICON, Palette.TABLES));
	}

	@Test
	void selectUnionsItsGroups() {
		assertEquals(concepts("basalt", "cinder", "ember", "granite"),
				new Palette(List.of(FIRE, EARTH), List.of(), List.of()).candidates(LEXICON));
	}

	@Test
	void subselectIntersectsTheSelection() {
		assertEquals(concepts("cinder"),
				new Palette(List.of(FIRE), List.of(WAR), List.of()).candidates(LEXICON));
	}

	@Test
	void cullRemovesFromWhatSurvived() {
		assertEquals(concepts("ember"),
				new Palette(List.of(FIRE), List.of(), List.of(WAR)).candidates(LEXICON));
	}

	@Test
	void anUnknownSelectionWidensToTheWholeLexiconAndSaysSo() {
		Palette.Resolution resolution =
				new Palette(List.of(NOWHERE), List.of(), List.of()).resolve(LEXICON);

		assertEquals(LEXICON.concepts(), resolution.candidates());
		assertEquals(Set.of(Palette.Widening.SELECT), resolution.widenings());
	}

	@Test
	void aDisjointSubselectionKeepsTheSelection() {
		Palette.Resolution resolution =
				new Palette(List.of(FIRE), List.of(EARTH), List.of()).resolve(LEXICON);

		assertEquals(concepts("cinder", "ember"), resolution.candidates());
		assertEquals(Set.of(Palette.Widening.SUBSELECT), resolution.widenings());
	}

	@Test
	void aCullThatSwallowsEverythingIsSkipped() {
		Palette.Resolution resolution =
				new Palette(List.of(FIRE), List.of(), List.of(FIRE)).resolve(LEXICON);

		assertEquals(concepts("cinder", "ember"), resolution.candidates());
		assertEquals(Set.of(Palette.Widening.CULL), resolution.widenings());
	}

	@Test
	void everyStageCanWidenAtOnce() {
		Palette.Resolution resolution =
				new Palette(List.of(NOWHERE), List.of(NOWHERE), List.of(FIRE, EARTH)).resolve(LEXICON);

		assertEquals(LEXICON.concepts(), resolution.candidates());
		assertEquals(Set.of(Palette.Widening.SELECT, Palette.Widening.SUBSELECT,
				Palette.Widening.CULL), resolution.widenings());
	}

	@Test
	void candidatesAreSortedForSeededPicks() {
		List<Identifier> candidates =
				new Palette(List.of(EARTH, FIRE), List.of(), List.of()).candidates(LEXICON);

		for (int i = 1; i < candidates.size(); i++) {
			assertTrue(candidates.get(i - 1).compareTo(candidates.get(i)) < 0,
					"candidates must be sorted and deduplicated: " + candidates);
		}
	}

	/**
	 * Adversarial, exhaustive: every subset of a group universe in every one of the three stages
	 * at once. The universe deliberately mixes real groups, a group no concept is in, and a group
	 * every concept is in, so selections that resolve to nothing, subselections disjoint from their
	 * selection, and culls that swallow their own selection all appear — including all three
	 * failing together.
	 *
	 * <p>2^6 = 64 subsets per stage, 64^3 = 262144 palettes. Not one may return an empty table.
	 */
	@Test
	void noPaletteOverAnyGroupsCanProduceAnEmptyTable() {
		List<Identifier> universe = List.of(FIRE, EARTH, WAR, NOWHERE, id("dwarfcraft:everything"),
				id("dwarfcraft:also_nowhere"));
		Lexicon lexicon = lexicon(Map.of(
				"ember", List.of(FIRE, id("dwarfcraft:everything")),
				"cinder", List.of(FIRE, WAR, id("dwarfcraft:everything")),
				"granite", List.of(EARTH, id("dwarfcraft:everything")),
				"basalt", List.of(EARTH, WAR, id("dwarfcraft:everything"))));

		int subsets = 1 << universe.size();
		int checked = 0;
		Set<Palette.Widening> exercised = EnumSet.noneOf(Palette.Widening.class);

		for (int s = 0; s < subsets; s++) {
			List<Identifier> select = subset(universe, s);

			for (int b = 0; b < subsets; b++) {
				List<Identifier> subselect = subset(universe, b);

				for (int c = 0; c < subsets; c++) {
					Palette palette = new Palette(select, subselect, subset(universe, c));
					Palette.Resolution resolution = palette.resolve(lexicon);

					assertFalse(resolution.candidates().isEmpty(),
							"empty candidate table from " + palette);
					exercised.addAll(resolution.widenings());
					checked++;
				}
			}
		}

		assertEquals(subsets * subsets * subsets, checked);

		// Without this the sweep could pass by never building a palette that needs to widen, which
		// would make it a test of nothing.
		assertEquals(EnumSet.allOf(Palette.Widening.class), exercised,
				"the sweep never exercised every widening path");
	}

	/**
	 * The same claim against the real shipped lexicon, with palettes drawn at random from its own
	 * groups plus ids that are in it nowhere. Seeded so a failure is reproducible.
	 */
	@Test
	void noRandomPaletteOverTheShippedLexiconCanProduceAnEmptyTable() {
		Lexicon shipped = ShippedLexicon.load();

		List<Identifier> universe = new ArrayList<>(shipped.symbolGroups());
		for (int i = 0; i < 5; i++) {
			universe.add(id("junk:group_" + i));
		}

		Random random = new Random(0xDEADBEEFL);

		for (int trial = 0; trial < 20_000; trial++) {
			Palette palette = new Palette(randomGroups(random, universe),
					randomGroups(random, universe), randomGroups(random, universe));

			assertFalse(palette.candidates(shipped).isEmpty(),
					"empty candidate table on trial " + trial + " from " + palette);
		}
	}

	private static List<Identifier> randomGroups(Random random, List<Identifier> universe) {
		int size = random.nextInt(universe.size() + 1);
		List<Identifier> groups = new ArrayList<>(size);

		for (int i = 0; i < size; i++) {
			groups.add(universe.get(random.nextInt(universe.size())));
		}

		return groups;
	}

	private static List<Identifier> subset(List<Identifier> universe, int mask) {
		List<Identifier> chosen = new ArrayList<>(Integer.bitCount(mask));

		for (int i = 0; i < universe.size(); i++) {
			if ((mask & (1 << i)) != 0) {
				chosen.add(universe.get(i));
			}
		}

		return chosen;
	}

	private static Lexicon lexicon(Map<String, List<Identifier>> conceptGroups) {
		Map<Identifier, LexiconEntry> entries = new HashMap<>();

		conceptGroups.forEach((concept, groups) -> entries.put(id("dwarfcraft:" + concept),
				new LexiconEntry(Map.of(id("dwarfcraft:noun"), concept), Set.of(), Set.copyOf(groups),
						Optional.empty())));

		return Lexicon.of(entries);
	}

	private static List<Identifier> concepts(String... names) {
		List<Identifier> ids = new ArrayList<>(names.length);

		for (String name : names) {
			ids.add(id("dwarfcraft:" + name));
		}

		return ids;
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
