package com.dwarfcraft.sim.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.LexiconWordTables;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * §2.2's substitution rule, and the one property it is easy to get wrong: it repeats.
 *
 * <p>Every case here runs the shipped lines against the shipped tables, through the real loaders, so
 * a title that would come out with a hole in it fails the build rather than the world.
 */
class TokenSubstituterTest {
	private static final Lexicon LEXICON = ShippedLexicon.load();
	private static final WordTables WORDS = new LexiconWordTables(LEXICON, PaletteSet.UNRESTRICTED);

	/**
	 * The one shipped directory this class cannot check. Named here rather than imported, because
	 * {@code sim.text} knowing what a sentence bank is would be the dependency
	 * {@code TextIsNotBookAwareTest} exists to refuse.
	 */
	private static final String PROSE_BANKS = "event_prose/";

	private static final Identifier ART = id("dwarfcraft:book_art");
	private static final Identifier INSTRUCTION = id("dwarfcraft:book_instruction");

	/** No line a shipped set can produce reaches a player with a slot still in it. */
	@Test
	void everyShippedLineResolvesCompletely() {
		ShippedTextSets.withShipped(sets -> {
			RandomSource random = RandomSource.create(9001L);

			for (Identifier name : sets.names()) {
				if (name.getPath().startsWith(PROSE_BANKS)) {
					// Written in a wider vocabulary than a title's: an account's own slots and its
					// dates, which only the system holding an account can fill. Their lines are
					// checked for holes against that vocabulary in EventNarratorTest, which is the
					// only place the check means anything.
					continue;
				}

				TextSet set = sets.get(name).orElseThrow();

				for (String line : set.lines()) {
					String filled = TokenSubstituter.substitute(line,
							new StandardTokens("Kragspire", WORDS, sets), random);

					assertFalse(filled.contains("["),
							"unfilled slot in " + name + ": " + line + " -> " + filled);
				}
			}
		});
	}

	/**
	 * <b>The case single-pass substitution passes anyway.</b> A work with nothing to be titled after
	 * is given the literal text {@code [NOUN]} as its subject (§2.2). One pass turns {@code [NAME]}
	 * into {@code [NOUN]} and stops there, which looks fine until you read the title.
	 */
	@Test
	void aTokenYieldingATokenResolvesFully() {
		ShippedTextSets.withShipped(sets -> {
			String filled = TokenSubstituter.substitute("[NAME]",
					new StandardTokens("[NOUN]", WORDS, sets), RandomSource.create(7L));

			assertNotEquals("[NOUN]", filled, "substitution ran once and stopped (§2.2)");
			assertTrue(shippedNouns().contains(filled),
					"the fallback produced something other than a noun from the tables: " + filled);
		});
	}

	/** And it repeats past two levels: a phrase is authored in tokens of its own. */
	@Test
	void anAuthoredPhraseExpandsItsOwnTokens() {
		ShippedTextSets.withShipped(sets -> {
			for (long seed = 0; seed < 200; seed++) {
				String filled = TokenSubstituter.substitute("[NAME]: [PHRASE]",
						new StandardTokens("[NOUN]", WORDS, sets), RandomSource.create(seed));

				assertFalse(filled.contains("["), "phrase left a slot behind: " + filled);
				assertTrue(filled.contains(": "), "the authored line was not preserved: " + filled);
			}
		});
	}

	/** Two slots are two draws, not one word repeated. */
	@Test
	void eachOccurrenceResolvesSeparately() {
		ShippedTextSets.withShipped(sets -> {
			Set<String> seen = new TreeSet<>();

			for (long seed = 0; seed < 50; seed++) {
				String filled = TokenSubstituter.substitute("[NOUN] [NOUN]",
						new StandardTokens("unused", WORDS, sets), RandomSource.create(seed));
				String[] words = filled.split(" ");

				assertEquals(2, words.length, filled);
				seen.add(words[0].equals(words[1]) ? "same" : "different");
			}

			assertTrue(seen.contains("different"), "both slots always drew the same word");
		});
	}

	/** A slot nothing defines stays visible rather than becoming a hole, and the loop still ends. */
	@Test
	void anUnknownTokenSurvivesAsText() {
		ShippedTextSets.withShipped(sets -> assertEquals("Of [SOMETHING] and Kragspire",
				TokenSubstituter.substitute("Of [SOMETHING] and [NAME]",
						new StandardTokens("Kragspire", WORDS, sets), RandomSource.create(3L))));
	}

	/** A token that expands to itself never converges. Fail loudly rather than truncate. */
	@Test
	void aCircularTokenThrows() {
		TokenSource loop = (token, random) ->
				token.equals("LOOP") ? Optional.of("[LOOP]") : Optional.empty();

		assertThrows(IllegalStateException.class, () ->
				TokenSubstituter.substitute("A [LOOP]", loop, RandomSource.create(1L)));
	}

	/** A vocabulary that widens to nothing would leave a hole no later pass can see. */
	@Test
	void aBlankFillThrows() {
		TokenSource blank = (token, random) -> Optional.of(" ");

		assertThrows(IllegalStateException.class, () ->
				TokenSubstituter.substitute("[NOUN]", blank, RandomSource.create(1L)));
	}

	/** A word carrying a regex replacement character is a word. */
	@Test
	void aFillIsTextNotAReplacementPattern() {
		TokenSource dollars = (token, random) -> Optional.of("$1\\");

		assertEquals("A $1\\", TokenSubstituter.substitute("A [NOUN]", dollars,
				RandomSource.create(1L)));
	}

	@Test
	void theSameSeedRebuildsTheSameLine() {
		ShippedTextSets.withShipped(sets -> {
			String line = "[NAME], [ANY_AGE] and [ADJ] — [PHRASE], and [ANY_PRONOUN] knew it";

			assertEquals(
					TokenSubstituter.substitute(line, new StandardTokens("Urist", WORDS, sets),
							RandomSource.create(42L)),
					TokenSubstituter.substitute(line, new StandardTokens("Urist", WORDS, sets),
							RandomSource.create(42L)));
		});
	}

	@Test
	void noArtNameStripsOnlyALeadingArticle() {
		ShippedTextSets.withShipped(sets -> {
			assertEquals("Fortress", noArtName("The Fortress", sets));
			assertEquals("Anvil of Kings", noArtName("An Anvil of Kings", sets));
			// Not an article: the word merely starts with one.
			assertEquals("Anvil", noArtName("Anvil", sets));
			assertEquals("Thermal Vents", noArtName("Thermal Vents", sets));
		});
	}

	@Test
	void nameKeepsTheArticleThatNoArtNameDrops() {
		ShippedTextSets.withShipped(sets -> assertEquals("The Fortress",
				TokenSubstituter.substitute("[NAME]",
						new StandardTokens("The Fortress", WORDS, sets), RandomSource.create(1L))));
	}

	/** {@code [ADJ]} is an adjective, not whatever noun the palette happened to admit. */
	@Test
	void adjectivesComeFromTheAdjectiveForms() {
		Set<String> adjectives = formsNamed(LexiconWordTables.ADJECTIVE);
		RandomSource random = RandomSource.create(5L);

		for (int i = 0; i < 200; i++) {
			assertTrue(adjectives.contains(WORDS.adjective(random).orElseThrow()),
					"an adjective slot drew a word with no adjective form");
		}
	}

	/** With no tables, the language slots stay visible instead of failing or emptying the line. */
	@Test
	void wordlessTablesLeaveTheSlotsInPlace() {
		ShippedTextSets.withShipped(sets -> assertEquals("The [ADJ] [NOUN] of Kragspire",
				TokenSubstituter.substitute("The [ADJ] [NOUN] of [NAME]",
						new StandardTokens("Kragspire", WordTables.NONE, sets),
						RandomSource.create(1L))));
	}

	private static String noArtName(String subject, TextSets sets) {
		return TokenSubstituter.substitute("[NO_ART_NAME]",
				new StandardTokens(subject, WORDS, sets), RandomSource.create(1L));
	}

	private static Set<String> shippedNouns() {
		return formsNamed(LexiconWordTables.NOUN);
	}

	private static Set<String> formsNamed(Identifier form) {
		Set<String> words = new TreeSet<>();

		for (Identifier concept : LEXICON.concepts()) {
			LEXICON.get(concept).flatMap(entry -> entry.form(form)).ifPresent(words::add);
		}

		assertFalse(words.isEmpty(), "no shipped concept has the form " + form);
		return words;
	}

	private static Identifier id(String value) {
		return Identifier.parse(value);
	}

	/** Keeps the set ids these cases lean on honest if a shipped file is renamed. */
	@Test
	void theTitleSetsThisTestNamesExist() {
		ShippedTextSets.withShipped(sets ->
				assertEquals(List.of(true, true, true, true, true),
						List.of(sets.contains(ART), sets.contains(INSTRUCTION),
								sets.contains(StandardTokens.PRONOUNS),
								sets.contains(StandardTokens.AGE_TERMS),
								sets.contains(StandardTokens.PHRASES))));
	}
}
