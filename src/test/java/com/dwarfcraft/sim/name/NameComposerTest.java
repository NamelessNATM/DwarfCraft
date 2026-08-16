package com.dwarfcraft.sim.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.LexiconEntry;
import com.dwarfcraft.sim.lexicon.Palette;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

class NameComposerTest {
	private static final Lexicon SHIPPED = ShippedLexicon.load();

	private static final NameGrammar GRAMMAR = ShippedNameTypes.load();

	private static final Identifier DWARVISH = id("dwarvish");

	@Test
	void aComposedNameIsConceptsAndTagsRatherThanText() {
		Name name = NameComposer.person(SHIPPED, DWARVISH, GRAMMAR, RandomSource.create(7));

		assertEquals(DWARVISH, name.language());
		assertEquals(NameTypes.PERSON, name.nameType());
		assertEquals(List.of(id("front_compound"), id("rear_compound")),
				name.parts().stream().map(Name.Part::partOfSpeech).toList());

		for (Name.Part part : name.parts()) {
			assertTrue(SHIPPED.get(part.concept()).isPresent(),
					part.concept() + " is not a concept the lexicon holds");
		}
	}

	@Test
	void theSameStreamComposesTheSameName() {
		assertEquals(NameComposer.person(SHIPPED, DWARVISH, GRAMMAR, RandomSource.create(11)),
				NameComposer.person(SHIPPED, DWARVISH, GRAMMAR, RandomSource.create(11)));
	}

	@Test
	void aWorldOfPeopleIsNotAWorldOfOneName() {
		RandomSource random = RandomSource.create(3);
		Set<Name> distinct = new HashSet<>();

		for (int i = 0; i < 200; i++) {
			distinct.add(NameComposer.person(SHIPPED, DWARVISH, GRAMMAR, random));
		}

		assertTrue(distinct.size() > 50, "200 people share only " + distinct.size() + " names");
	}

	@Test
	void everySlotDrawsFromTheConceptsThatDeclareIt() {
		RandomSource random = RandomSource.create(5);

		for (int i = 0; i < 100; i++) {
			for (Name.Part part : NameComposer.person(SHIPPED, DWARVISH, GRAMMAR, random).parts()) {
				assertTrue(SHIPPED.get(part.concept()).orElseThrow().hasUsage(part.partOfSpeech()),
						part.concept() + " does not declare itself usable as " + part.partOfSpeech());
			}
		}
	}

	/**
	 * <b>§S10.6.</b> Every slot of the descriptive form draws a concept that declares it — no slot
	 * falls through §S10.4's widening, which is what "the usage data is authored" means. The two
	 * adjectives are one slot id twice, so this also pins that the list is ordered rather than keyed.
	 *
	 * <p>Every gate is <em>forced</em> rather than waited for: the inner adjective lands in one name
	 * in two hundred (§S10.12), so a hundred composed names would leave the slot this is here to check
	 * unfilled in all but a couple of runs, and green either way.
	 */
	@Test
	void everySlotOfTheDescriptiveFormDrawsFromConceptsThatDeclareIt() {
		RandomSource random = RandomSource.create(17);

		assertEquals(
				List.of(id("front_compound"), id("rear_compound"), id("adjective"), id("adjective"),
						id("the_x"), id("name_noun"), id("of_x")),
				NameComposer.SLOTS,
				"the slot order is §S10.6's, and it is the render order");

		FullForm everything = new FullForm(0, true, true, true, 0);

		for (int i = 0; i < 100; i++) {
			Name name = NameComposer.compose(SHIPPED, PaletteSet.UNRESTRICTED, DWARVISH,
					NameTypes.PERSON, NameShape.BOTH, Optional.of(everything), random);

			assertEquals(NameComposer.SLOTS,
					name.parts().stream().map(Name.Part::partOfSpeech).toList());

			for (Name.Part part : name.parts()) {
				LexiconEntry entry = SHIPPED.get(part.concept()).orElseThrow();

				assertTrue(entry.hasUsage(part.partOfSpeech()),
						part.concept() + " does not declare itself usable as " + part.partOfSpeech()
								+ ", so that slot widened past the usage filter");

				// An adjective slot filled by a word with no adjective form would render as a noun
				// and carry no ordering value for §S10.11 to compare.
				if (part.partOfSpeech().equals(id("adjective"))) {
					assertTrue(entry.form(id("adjective")).isPresent(),
							part.concept() + " is drawn as an adjective but has no adjective form");
				}
			}
		}
	}

	/**
	 * <b>The inner adjective, forced.</b> Both adjective slots filled, and the assertion is that they
	 * are two parts in list order rather than one part with a flag — §S10.6's "outer" and "inner" are
	 * first-and-second-in-order, which is what makes §S10.11's swap a reordering.
	 *
	 * <p>Constructed rather than sampled. At the shipped rate this shape appears in about one name in
	 * two hundred, so waiting for it means a test that passes whether or not the gate exists.
	 */
	@Test
	void bothAdjectiveSlotsCanBeForced() {
		Name name = NameComposer.compose(SHIPPED, PaletteSet.UNRESTRICTED, DWARVISH, NameTypes.REGION,
				NameShape.FULL_FORM_ONLY, Optional.of(new FullForm(0, true, true, false, 0)),
				RandomSource.create(23));

		assertEquals(List.of(id("adjective"), id("adjective"), id("name_noun"), id("of_x")),
				name.parts().stream().map(Name.Part::partOfSpeech).toList(),
				"the two adjectives are one slot id twice, in order, with no prefix between them");

		for (Name.Part part : name.parts().subList(0, 2)) {
			assertTrue(SHIPPED.get(part.concept()).orElseThrow().form(id("adjective")).isPresent(),
					part.concept() + " is drawn as an adjective but has no adjective form");
		}
	}

	/** One adjective takes the outer position; the prefix is the same rate's other slot (§S10.14). */
	@Test
	void aSingleAdjectiveAndThePrefixFillTheirOwnSlots() {
		Name name = NameComposer.compose(SHIPPED, PaletteSet.UNRESTRICTED, DWARVISH, NameTypes.REGION,
				NameShape.FULL_FORM_ONLY, Optional.of(new FullForm(1, true, false, true, 1)),
				RandomSource.create(29));

		assertEquals(List.of(id("adjective"), id("the_x"), id("name_noun"), id("of_x")),
				name.parts().stream().map(Name.Part::partOfSpeech).toList());

		Name bare = NameComposer.compose(SHIPPED, PaletteSet.UNRESTRICTED, DWARVISH, NameTypes.REGION,
				NameShape.FULL_FORM_ONLY, Optional.of(new FullForm(0, false, false, false, 0)),
				RandomSource.create(29));

		assertEquals(List.of(id("name_noun"), id("of_x")),
				bare.parts().stream().map(Name.Part::partOfSpeech).toList(),
				"an ungated full form is the head noun and its of-phrase; the rest are gated slots");
	}

	/**
	 * <b>A person's shape is the row's, not this method's.</b> The shipped person row is class A, so
	 * asserting against the shipped table cannot tell "reads the row" from "assumes class A" — the
	 * table is therefore rewritten to class C, and a person composed against it is the descriptive
	 * form. A pack that retunes {@link NameTypes#PERSON} retunes what people are called, which is what
	 * putting the row in a datapack was for.
	 */
	@Test
	void aPersonTakesTheShapeThePersonRowSelects() {
		NameGrammar classC = NameGrammar.of(Map.of(NameTypes.PERSON, new NameType(0, 1)));
		RandomSource random = RandomSource.create(19);

		for (int i = 0; i < 200; i++) {
			List<Identifier> slots = NameComposer.person(SHIPPED, DWARVISH, classC, random).parts()
					.stream().map(Name.Part::partOfSpeech).toList();

			assertTrue(slots.contains(id("name_noun")), "a class-C person is the full form: " + slots);
			assertFalse(slots.contains(id("front_compound")),
					"a class-C person carries no compound: " + slots);
		}
	}

	/**
	 * A grammar table that declares no person is a caller asking for a name no pack defines, and it
	 * throws for the same reason any undeclared type does — a figure whose people cannot be named is
	 * worth failing over, not worth naming from a fallback row nobody authored (§S10.4).
	 */
	@Test
	void aTableWithNoPersonRowNamesNobody() {
		NameGrammar noPeople = NameGrammar.of(Map.of(NameTypes.REGION, new NameType(0, 1)));

		assertThrows(IllegalArgumentException.class,
				() -> NameComposer.person(SHIPPED, DWARVISH, noPeople, RandomSource.create(1)));
	}

	/** A shape drawn without the gates it needs, or with gates nothing will read, is a caller bug. */
	@Test
	void aShapeAndItsGatesCannotDisagree() {
		assertThrows(IllegalArgumentException.class,
				() -> NameComposer.compose(SHIPPED, PaletteSet.UNRESTRICTED, DWARVISH, NameTypes.REGION,
						NameShape.FULL_FORM_ONLY, Optional.empty(), RandomSource.create(1)));

		assertThrows(IllegalArgumentException.class,
				() -> NameComposer.compose(SHIPPED, PaletteSet.UNRESTRICTED, DWARVISH, NameTypes.PERSON,
						NameShape.COMPOUND_ONLY, Optional.of(new FullForm(0, true, false, false, 0)),
						RandomSource.create(1)));
	}

	/**
	 * The public entry composes through the table: the name type selects the row, the row selects the
	 * shape, and an undeclared type throws rather than widening to a bare compound.
	 */
	@Test
	void composingThroughTheGrammarTableTakesTheRowsShape() {
		NameGrammar grammar = ShippedNameTypes.load();
		RandomSource random = RandomSource.create(53);

		for (int i = 0; i < 200; i++) {
			Name region = NameComposer.compose(SHIPPED, PaletteSet.UNRESTRICTED, DWARVISH,
					NameTypes.REGION, grammar, random);

			assertTrue(region.parts().stream().anyMatch(part -> part.partOfSpeech().equals(id("name_noun"))),
					"a class-C name is the full descriptive form, always");
			assertFalse(region.parts().stream().anyMatch(part -> part.partOfSpeech().equals(id("front_compound"))),
					"a class-C name carries no compound");
		}

		assertThrows(IllegalArgumentException.class,
				() -> NameComposer.compose(SHIPPED, PaletteSet.UNRESTRICTED, DWARVISH, id("beast"),
						grammar, RandomSource.create(1)));
	}

	/**
	 * The shipped pack authors all of it. A slot no concept declares still composes — the filter
	 * gives way (§S10.4) — so the only thing that would report a slot nobody filled in is this.
	 */
	@Test
	void theShippedLexiconAuthorsEverySlot() {
		for (Identifier slot : NameComposer.SLOTS) {
			assertFalse(SHIPPED.withUsage(slot).isEmpty(),
					"no shipped concept declares " + slot + ", so every draw for it widens to the "
							+ "whole lexicon and the slot's usage data does not exist");
		}
	}

	@Test
	void aPaletteNarrowsWhatAPeopleIsNamedFrom() {
		PaletteSet craft = new PaletteSet(Map.of(
				id("front_compound"), new Palette(List.of(id("craft")), List.of(), List.of()),
				id("rear_compound"), new Palette(List.of(id("craft")), List.of(), List.of())));

		List<Identifier> allowed = SHIPPED.symbolGroup(id("craft"));
		assertFalse(allowed.isEmpty(), "the shipped lexicon has no craft concepts to narrow to");

		RandomSource random = RandomSource.create(13);

		for (int i = 0; i < 50; i++) {
			for (Name.Part part : NameComposer.person(SHIPPED, craft, DWARVISH, GRAMMAR, random).parts()) {
				assertTrue(allowed.contains(part.concept()),
						part.concept() + " is outside the palette this culture names from");
			}
		}
	}

	@Test
	void aLexiconWhoseConceptsDeclineEverySlotStillNamesPeople() {
		// §S10.4: an empty candidate table is the defect, so the usage filter is what gives way. A
		// pack that shipped no usage flags would otherwise leave every person nameless, and a figure
		// is minted with a name or not at all.
		Lexicon unhelpful = Lexicon.of(Map.of(
				id("silence"),
			new LexiconEntry(Map.of(id("noun"), "silence"), Set.of(), Set.of(), Optional.empty())));

		Name name = NameComposer.person(unhelpful, DWARVISH, GRAMMAR, RandomSource.create(1));

		assertEquals(List.of(id("silence"), id("silence")),
				name.parts().stream().map(Name.Part::concept).toList());
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
