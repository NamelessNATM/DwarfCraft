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

	/** All seven slots of §S10.6, in the order they occupy when present. */
	private static final Name FULL_FORM = new Name(DWARVISH, PERSON, List.of(
			part("iron", "front_compound"),
			part("oath", "rear_compound"),
			part("shadow", "adjective"),
			part("iron", "adjective"),
			part("gem", "the_x"),
			part("anvil", "name_noun"),
			part("mountain", "of_x")));

	/**
	 * <b>§S10.6, §S10.9.</b> A name carrying every slot renders them in slot order, in both renderers.
	 * The walk is over the parts list, so order is what the composer put there and nothing re-sorts
	 * it.
	 *
	 * <p>These two strings are §S10.9's whole spec at once: one article before the first filled slot of
	 * {adjective, adjective, the_x, name_noun}, a space between consecutive slots, the {@code -}
	 * between the prefix and the head noun only, {@code "of "} before the last slot — and the native
	 * form as three space-separated groups fused with nothing inside them.
	 */
	@Test
	void everySlotRendersInSlotOrder() {
		assertEquals("Ironoath the Shadowy Iron Gem-Anvil of Mountains", english().render(FULL_FORM));
		assertEquals("Angkadeth Eshtanangzasitostar Oddom", nativeRenderer().render(FULL_FORM));
	}

	/**
	 * <b>§S10.16(3), the article.</b> Both adjectives filled is the case that forces grouping, and the
	 * failure it forces is one article per slot: <i>the Shadowy the Iron the Gem the Anvil</i>. The
	 * count is asserted rather than the string, so this fails on a second article wherever it lands.
	 *
	 * <p>The negative controls are the group's other entry points: with no prefix and with no
	 * adjectives at all, the article still appears exactly once, because it belongs to the phrase
	 * rather than to the slot that happens to carry it in the full form.
	 */
	@Test
	void theArticleIsLatchedOncePerGroup() {
		assertEquals(1, articles(english().render(FULL_FORM)));
		assertEquals("Ironoath the Shadowy Iron Anvil of Mountains",
				english().render(withoutSlots(FULL_FORM, "the_x")));
		assertEquals("Ironoath the Anvil of Mountains",
				english().render(withoutSlots(FULL_FORM, "adjective", "the_x")));
	}

	/**
	 * <b>§S10.16(3), the hyphen.</b> It joins the prefix to the head noun and nothing else — not two
	 * adjectives, not an adjective to the noun the prefix did not land in front of, and not the
	 * of-phrase, which is outside the group the prefix reaches into.
	 */
	@Test
	void theHyphenAppearsOnlyBetweenThePrefixAndTheHeadNoun() {
		assertEquals("Ironoath the Shadowy Iron Gem-Anvil of Mountains", english().render(FULL_FORM));
		assertFalse(english().render(withoutSlots(FULL_FORM, "the_x")).contains("-"),
				"nothing but the prefix hyphenates");
		assertFalse(english().render(withoutSlots(FULL_FORM, "name_noun")).contains("-"),
				"a prefix with no head noun after it must not trail a hyphen onto the of-phrase");
	}

	/**
	 * <b>§S10.16(3), the native fusion.</b> Slots 2–5 are one agglutinated token and the article, the
	 * hyphen and the {@code of} are absent from it — they are English syntax, and a cipher emitting
	 * them would be rendering half a name in the wrong tongue (§S10.9).
	 *
	 * <p><b>§S10.9: the fusion inherits the tuple's order.</b> Reversing the two adjectives in the
	 * stored name reverses them inside the token, which is the trade Entry 5 made when every language
	 * became a cipher over one lexicon — recorded here so it is not filed later as a defect.
	 */
	@Test
	void theNativeFormFusesTheDescriptiveGroup() {
		String rendered = nativeRenderer().render(FULL_FORM);

		assertEquals("Angkadeth Eshtanangzasitostar Oddom", rendered);
		assertEquals(2, rendered.chars().filter(character -> character == ' ').count(),
				"three groups, so two spaces");
		assertFalse(rendered.contains("-"));
		assertFalse(rendered.toLowerCase(java.util.Locale.ROOT).contains(" the "));
		assertFalse(rendered.toLowerCase(java.util.Locale.ROOT).contains(" of "));

		List<Name.Part> swapped = new java.util.ArrayList<>(FULL_FORM.parts());
		java.util.Collections.swap(swapped, 2, 3);

		assertEquals("Angkadeth Angeshtanzasitostar Oddom",
				nativeRenderer().render(new Name(DWARVISH, PERSON, swapped)));
	}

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

	/**
	 * A name in a language no pack defines still renders — every slot falls back to English.
	 *
	 * <p>The token is one no race declares, deliberately: this used to be elvish, which ships as of
	 * T1.4, and a case that goes green because the tongue arrived is a case that stopped being
	 * tested.
	 */
	@Test
	void anUnknownLanguageWidensToEnglish() {
		Name untongued = new Name(id("dwarfcraft:no_such_tongue"), PERSON, IRONOATH.parts());

		assertEquals("Ironoath Mountains", nativeRenderer().render(untongued));
		assertFalse(nativeRenderer().translatesFully(untongued));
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

	/** How many articles the rendered name carries, counted as words so "Theodore" is not one. */
	private static long articles(String rendered) {
		return java.util.Arrays.stream(rendered.split(" "))
				.filter(word -> word.equalsIgnoreCase("the"))
				.count();
	}

	/** The same name with some slots never drawn — an omitted slot is an absent part (§S10.6). */
	private static Name withoutSlots(Name name, String... slots) {
		List<Identifier> dropped = java.util.Arrays.stream(slots)
				.map(slot -> id("dwarfcraft:" + slot))
				.toList();

		return new Name(name.language(), name.nameType(), name.parts().stream()
				.filter(part -> !dropped.contains(part.partOfSpeech()))
				.toList());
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
