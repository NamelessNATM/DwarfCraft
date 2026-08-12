package com.dwarfcraft.sim.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.Set;

class NameComposerTest {
	private static final Lexicon SHIPPED = ShippedLexicon.load();

	private static final Identifier DWARVISH = id("dwarvish");

	@Test
	void aComposedNameIsConceptsAndTagsRatherThanText() {
		Name name = NameComposer.person(SHIPPED, DWARVISH, RandomSource.create(7));

		assertEquals(DWARVISH, name.language());
		assertEquals(NameComposer.PERSON, name.nameType());
		assertEquals(List.of(id("front_compound"), id("rear_compound")),
				name.parts().stream().map(Name.Part::partOfSpeech).toList());

		for (Name.Part part : name.parts()) {
			assertTrue(SHIPPED.get(part.concept()).isPresent(),
					part.concept() + " is not a concept the lexicon holds");
		}
	}

	@Test
	void theSameStreamComposesTheSameName() {
		assertEquals(NameComposer.person(SHIPPED, DWARVISH, RandomSource.create(11)),
				NameComposer.person(SHIPPED, DWARVISH, RandomSource.create(11)));
	}

	@Test
	void aWorldOfPeopleIsNotAWorldOfOneName() {
		RandomSource random = RandomSource.create(3);
		Set<Name> distinct = new HashSet<>();

		for (int i = 0; i < 200; i++) {
			distinct.add(NameComposer.person(SHIPPED, DWARVISH, random));
		}

		assertTrue(distinct.size() > 50, "200 people share only " + distinct.size() + " names");
	}

	@Test
	void everySlotDrawsFromTheConceptsThatDeclareIt() {
		RandomSource random = RandomSource.create(5);

		for (int i = 0; i < 100; i++) {
			for (Name.Part part : NameComposer.person(SHIPPED, DWARVISH, random).parts()) {
				assertTrue(SHIPPED.get(part.concept()).orElseThrow().hasUsage(part.partOfSpeech()),
						part.concept() + " does not declare itself usable as " + part.partOfSpeech());
			}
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
			for (Name.Part part : NameComposer.person(SHIPPED, craft, DWARVISH, random).parts()) {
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
				id("silence"), new LexiconEntry(Map.of(id("noun"), "silence"), Set.of(), Set.of())));

		Name name = NameComposer.person(unhelpful, DWARVISH, RandomSource.create(1));

		assertEquals(List.of(id("silence"), id("silence")),
				name.parts().stream().map(Name.Part::concept).toList());
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
