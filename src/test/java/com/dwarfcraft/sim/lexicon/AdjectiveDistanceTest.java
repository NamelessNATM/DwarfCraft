package com.dwarfcraft.sim.lexicon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.CloseableResourceManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * <b>§S10.11 and §S10.16(4).</b> The ordering value is required on an adjective-capable concept,
 * forbidden on any other, and range-checked — all three at load, all three naming the word.
 *
 * <p>Every failure case here goes through a real datapack and the real {@link LexiconLoader},
 * because "fails at load" is the entire claim being tested. §S10.11 is the argument for taking the
 * strict side: the rule fires visibly about once per world (§S10.12) and nothing else in the game reads
 * the value (§S10.11), so a word that should have been 7 and silently read as 2 produces a
 * slightly-wrong name that looks like an ordinary name to anyone who does not already know the rule.
 * There is no second symptom anywhere. Load is the only place a mistake can surface, so a test that
 * only checked the codec in isolation would be checking the wrong thing.
 *
 * <p>The messages are asserted to name the offending word for the same reason. A reload that fails
 * with "a lexicon concept was rejected" against a pack of two hundred words costs the author a
 * bisect; §S10.11 says it names the word, so that is asserted rather than assumed.
 */
class AdjectiveDistanceTest {
	private static final Identifier ADJECTIVE = Identifier.parse("dwarfcraft:adjective");

	/**
	 * §S10.11, first direction. An adjective form with no value is the mistake §S10.11 is about: it is the
	 * one an author makes by adding a word, and the one nothing downstream would ever report.
	 */
	@Test
	void anAdjectiveWithNoOrderingValueFailsTheLoad(@TempDir Path pack) throws IOException {
		writeConcept(pack, "khazad", """
				{
				  "forms": {"dwarfcraft:noun": "khazad", "dwarfcraft:adjective": "khazadic"},
				  "usage": ["dwarfcraft:front_compound"],
				  "symbol_groups": ["dwarfcraft:oath"]
				}""");

		assertNamesTheWord(pack, "khazad");
	}

	/**
	 * §S10.11, other direction. Eligibility is the adjective form string and never the value, so this
	 * word cannot be drawn as an adjective at all — the value is unreachable data stating an intent
	 * nothing will honour, and its author believes they have ordered a word that will never order.
	 */
	@Test
	void anOrderingValueWithNoAdjectiveFormFailsTheLoad(@TempDir Path pack) throws IOException {
		writeConcept(pack, "khazad", """
				{
				  "forms": {"dwarfcraft:noun": "khazad"},
				  "adj_dist": 4,
				  "usage": ["dwarfcraft:front_compound"],
				  "symbol_groups": ["dwarfcraft:oath"]
				}""");

		assertNamesTheWord(pack, "khazad");
	}

	/**
	 * Both ends of 1..7. The low end matters because DF's own parser truncates to a byte and treats
	 * the result as signed, so {@code 200} arrives negative and sorts closest to the noun with no
	 * code path reading that as meaningful (§S10.13). There is no wrap-around reading here.
	 */
	@Test
	void anOutOfRangeOrderingValueFailsTheLoad(@TempDir Path pack) throws IOException {
		for (String distance : List.of("0", "8", "-1", "200")) {
			writeConcept(pack, "khazad", """
					{
					  "forms": {"dwarfcraft:noun": "khazad", "dwarfcraft:adjective": "khazadic"},
					  "adj_dist": %s,
					  "usage": ["dwarfcraft:front_compound"],
					  "symbol_groups": ["dwarfcraft:oath"]
					}""".formatted(distance));

			String message = assertNamesTheWord(pack, "khazad");
			assertTrue(message.contains(distance),
					() -> "the message does not quote back the rejected value: " + message);
		}
	}

	/** The ends of the range are inside it, not outside. A guard off by one at 2..6 still passes. */
	@Test
	void theEndsOfTheRangeAreAccepted(@TempDir Path pack) throws IOException {
		for (int distance : List.of(1, 7)) {
			writeConcept(pack, "khazad", """
					{
					  "forms": {"dwarfcraft:noun": "khazad", "dwarfcraft:adjective": "khazadic"},
					  "adj_dist": %d,
					  "usage": ["dwarfcraft:front_compound", "dwarfcraft:adjective"],
					  "symbol_groups": ["dwarfcraft:oath"]
					}""".formatted(distance));

			// The slot is declared because this pack has to load, and §S10.13 refuses a pack whose
			// adjective pool is empty. The range is what is under test; the usage flag is the price of
			// a one-concept pack that is expected to survive the reload.
			try (CloseableResourceManager resources = ShippedLexicon.manager(List.of(pack))) {
				assertEquals(Optional.of(distance),
						new LexiconLoader().reloadFrom(resources)
								.get(Identifier.parse("dwarfcraft:khazad"))
								.orElseThrow()
								.adjectiveDistance());
			}
		}
	}

	/**
	 * §S10.16(2)'s data half: the shipped lexicon holds the invariant in both directions. This is what
	 * makes the strictness affordable to have chosen — if the pairing were a nuisance the shipped
	 * pack would be the first place it showed.
	 */
	@Test
	void theShippedLexiconIsPairedInBothDirections() {
		Lexicon lexicon = ShippedLexicon.load();
		int adjectives = 0;

		for (Identifier concept : lexicon.concepts()) {
			LexiconEntry entry = lexicon.get(concept).orElseThrow();
			boolean adjectival = entry.forms().containsKey(ADJECTIVE);

			assertEquals(adjectival, entry.adjectiveDistance().isPresent(),
					concept + " breaks §S10.11's pairing: adjective form " + adjectival + ", ordering "
							+ "value " + entry.adjectiveDistance().isPresent());

			if (adjectival) {
				adjectives++;
			}
		}

		assertTrue(adjectives >= 10,
				"only " + adjectives + " shipped concepts carry an adjective form, which is too few "
						+ "for the pairing above to have been tested by anything");
	}

	/**
	 * A word that is skipped is worse than one that fails: it disappears from every index that would
	 * have offered it and composition draws from what is left, so the pack is quietly smaller than
	 * its author wrote. Asserted separately from the cases above because it is the loader's
	 * behaviour rather than the rule's, and every one of them depends on it.
	 */
	@Test
	void aRejectedConceptIsNotSilentlyDroppedFromTheLexicon(@TempDir Path pack) throws IOException {
		writeConcept(pack, "khazad", """
				{"forms": {"dwarfcraft:noun": "khazad", "dwarfcraft:adjective": "khazadic"}}""");

		try (CloseableResourceManager resources = ShippedLexicon.manager(List.of(ShippedLexicon.ROOT,
				pack))) {
			LexiconLoader loader = new LexiconLoader();

			assertThrows(IllegalStateException.class, () -> loader.reloadFrom(resources),
					"the broken concept was dropped and the rest of the pack loaded around it");
		}
	}

	/** Loads {@code pack} expecting a failure, and returns the message after asserting it names it. */
	private static String assertNamesTheWord(Path pack, String word) {
		try (CloseableResourceManager resources = ShippedLexicon.manager(List.of(pack))) {
			LexiconLoader loader = new LexiconLoader();

			String message = String.valueOf(
					assertThrows(IllegalStateException.class, () -> loader.reloadFrom(resources),
							"the pack loaded; §S10.11 says both directions fail at load").getMessage());

			assertTrue(message.contains(word),
					() -> "the failure does not name the offending word \"" + word + "\", so an author "
							+ "with a pack of two hundred words has to bisect for it: " + message);

			return message;
		}
	}

	private static void writeConcept(Path packRoot, String concept, String json) throws IOException {
		Path dir = packRoot.resolve("data").resolve("dwarfcraft").resolve("dwarfcraft")
				.resolve("lexicon");
		Files.createDirectories(dir);
		Files.writeString(dir.resolve(concept + ".json"), json);
	}
}
