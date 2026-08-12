package com.dwarfcraft.sim.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.language.Language;
import com.dwarfcraft.sim.language.Languages;
import com.dwarfcraft.sim.language.ShippedLanguages;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.CloseableResourceManager;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The done-criterion for §S10.2: one stored tuple, two renderers, and a third that costs no change
 * to what is stored. Everything here loads the shipped tables through the real loaders, so the
 * assertions are about what the game renders rather than about hand-built fixtures.
 */
class RendererTest {
	private static final Identifier DWARVISH = id("dwarfcraft:dwarvish");
	private static final Identifier PERSON = id("dwarfcraft:person");

	private static final Lexicon LEXICON = ShippedLexicon.load();
	private static final Languages LANGUAGES = ShippedLanguages.load();
	private static final Grammar GRAMMAR = shippedGrammar();

	/** "Ironoath of Mountains": a compound, then a glued slot that takes a different word form. */
	private static final Name IRONOATH = new Name(DWARVISH, PERSON, List.of(
			part("iron", "front_compound"),
			part("oath", "rear_compound"),
			part("mountain", "of_x")));

	@Test
	void oneTupleRendersInBothRenderers() {
		assertEquals("Ironoath of Mountains", english().render(IRONOATH));
		assertEquals("Angkadeth Oddom", nativeRenderer().render(IRONOATH));
	}

	/**
	 * The consequence §S10.2 promises: a renderer is a reader. A third one — here a debug renderer
	 * that shows the concept ids — is written without touching {@link Name}, and the tuple that goes
	 * to disk is byte-identical before and after all three have run.
	 */
	@Test
	void aThirdRendererNeedsNoChangeToStoredData() {
		Tag before = Name.CODEC.encodeStart(NbtOps.INSTANCE, IRONOATH).getOrThrow();

		NameRenderer concepts = name -> name.parts().stream()
				.map(part -> part.concept().toString())
				.collect(Collectors.joining("+"));

		String englishText = english().render(IRONOATH);
		String nativeText = nativeRenderer().render(IRONOATH);
		String conceptText = concepts.render(IRONOATH);

		assertEquals("dwarfcraft:iron+dwarfcraft:oath+dwarfcraft:mountain", conceptText);
		assertNotEquals(englishText, nativeText);
		assertNotEquals(englishText, conceptText);

		Tag after = Name.CODEC.encodeStart(NbtOps.INSTANCE, IRONOATH).getOrThrow();
		assertEquals(before, after, "rendering must not write back into the tuple");
		assertEquals(IRONOATH, Name.CODEC.parse(NbtOps.INSTANCE, after).getOrThrow());
	}

	/** A slot the cipher has no word for renders in English, not as a hole (§S10.4). */
	@Test
	void anUntranslatedConceptWidensToEnglish() {
		Languages partial = Languages.of(Map.of(DWARVISH,
				Language.authored(Map.of(id("dwarfcraft:iron"), "ang"))));
		NativeRenderer renderer = new NativeRenderer(GRAMMAR, partial, LEXICON);

		assertEquals("Angoath Mountains", renderer.render(IRONOATH));
		assertFalse(renderer.translatesFully(IRONOATH));
	}

	/** A name in a language no pack defines still renders — every slot falls back to English. */
	@Test
	void anUnknownLanguageWidensToEnglish() {
		Name elvish = new Name(id("dwarfcraft:elvish"), PERSON, IRONOATH.parts());

		assertEquals("Ironoath Mountains", nativeRenderer().render(elvish));
		assertFalse(nativeRenderer().translatesFully(elvish));
	}

	/** An unknown tag renders as a standalone noun rather than failing (§S10.4). */
	@Test
	void anUnknownPartOfSpeechWidensToTheNounForm() {
		Name tagged = new Name(DWARVISH, PERSON, List.of(part("iron", "no_such_tag")));

		assertFalse(GRAMMAR.defines(id("dwarfcraft:no_such_tag")));
		assertEquals("Iron", english().render(tagged));
		assertEquals("Ang", nativeRenderer().render(tagged));
	}

	/** {@code iron} ships no plural; the slot asking for one gets the noun rather than nothing. */
	@Test
	void aMissingWordFormWidensToTheNoun() {
		Name ofIron = new Name(DWARVISH, PERSON, List.of(part("iron", "of_x")));

		assertEquals(java.util.Optional.empty(),
				LEXICON.get(id("dwarfcraft:iron")).orElseThrow().form(id("dwarfcraft:noun_plural")),
				"this test is only meaningful while iron has no plural form");
		assertEquals("Of Iron", english().render(ofIron));
	}

	/** A concept the lexicon lost still names itself, so the broken datapack is visible in-game. */
	@Test
	void aMissingConceptRendersItsOwnId() {
		Name unknown = new Name(DWARVISH, PERSON, List.of(part("moonstone", "noun")));

		assertEquals("Moonstone", english().render(unknown));
	}

	/** The shipped tongue must say every shipped concept, or dwarvish names leak English words. */
	@Test
	void theShippedLanguageCoversEveryShippedConcept() {
		Language dwarvish = LANGUAGES.get(DWARVISH).orElseThrow();

		for (Identifier concept : LEXICON.concepts()) {
			assertTrue(dwarvish.covers(concept), concept + " has no dwarvish word");
		}
	}

	@Test
	void theShippedGrammarCoversEveryUsageSlot() {
		for (Identifier slot : LEXICON.usageFlags()) {
			assertTrue(GRAMMAR.defines(slot),
					slot + " is a usage flag no part of speech defines; names composed into that "
							+ "slot would all render as bare nouns");
		}
	}

	private static EnglishRenderer english() {
		return new EnglishRenderer(GRAMMAR, LEXICON);
	}

	private static NativeRenderer nativeRenderer() {
		return new NativeRenderer(GRAMMAR, LANGUAGES, LEXICON);
	}

	private static Grammar shippedGrammar() {
		try (CloseableResourceManager resources = TestPacks.shipped()) {
			return new GrammarLoader().reloadFrom(resources);
		}
	}

	private static Name.Part part(String concept, String partOfSpeech) {
		return new Name.Part(id("dwarfcraft:" + concept), id("dwarfcraft:" + partOfSpeech));
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
