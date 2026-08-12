package com.dwarfcraft.sim.narrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.LexiconWordTables;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.WordTables;
import com.dwarfcraft.sim.title.Binding;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * F1: an event as sentences, in a register, as one knower held it (§2.3).
 *
 * <p>Most of these run against a bank this test writes rather than against the shipped ones, so an
 * assertion can be an exact string. A test that only asserted "something came out" would pass
 * against a narrator that picked the wrong bank, ignored the pool, or reworded itself on every
 * call. The shipped banks get one test of their own and it is about authoring, not behaviour.
 *
 * <p>Where a telling could have drawn any of several lines, the test asks for more sentences than
 * the bank has and asserts on the whole set. Asking for one and asserting on it would be asserting
 * which line a seed happened to land on, which is a test of the RNG.
 */
class EventNarratorTest {
	private static final RegionId REGION = new RegionId(UUID.nameUUIDFromBytes("f1".getBytes()));
	private static final EventId EVENT = EventId.of(REGION, 1);

	private static final Identifier TEST_EVENT = Identifier.parse("dwarfcraft:test_event");
	private static final Identifier ART = Identifier.parse("dwarfcraft:book_art");
	private static final Identifier MANUAL = Identifier.parse("dwarfcraft:book_instruction");

	/** A type nothing ships a bank for, which is how "this event has nothing to say" is spelled. */
	private static final Identifier UNTOLD = Identifier.parse("dwarfcraft:no_such_event");

	/** More sentences than any bank here holds, so a telling is the whole of what it could draw. */
	private static final int EVERYTHING = 99;

	private static final KnowledgeFlags FLAGS = ShippedKnowledge.load();
	private static final KnowledgeFlag LINEAGE = FLAGS
			.flag(Identifier.parse("dwarfcraft:history/lineage/dynastic_succession")).orElseThrow();

	/** Noun bindings written by this test, so an assertion reads as the sentence does. */
	private static final Identifier TEST_NOUNS = Identifier.parse("dwarfcraft:test_noun/subject");
	private static final Binding KING = new Binding.OfNoun(TEST_NOUNS, TextSet.keyOf("the King"));
	private static final Binding FORTRESS =
			new Binding.OfNoun(TEST_NOUNS, TextSet.keyOf("the Fortress"));

	private static final NameRenderer NAMES = name -> "a name";

	@Test
	void theRegisterPicksTheBankAndTheTypeIsWhatItWidensTo() {
		withBank(bank -> {
			EventAccount account = subject(200);

			assertEquals(Set.of("art: the King in 200",
							"elapsed: 200, 0 years gone",
							"art: and that was the whole of it"),
					told(bank, account, KnowledgePool.EMPTY, 200, ART));

			assertEquals(Set.of("plain: the King in 200",
							"gate: the King, in 200",
							"gate: somebody, in 200",
							"elapsed: 200, 0 years gone"),
					told(bank, account, KnowledgePool.EMPTY, 200, MANUAL),
					"a register with no bank of its own widens to the type's (§S10.4)");
		});
	}

	/** An event type no pack has words for says nothing, rather than saying a placeholder. */
	@Test
	void anEventWithNoBankNarratesToNothing() {
		withBank(bank -> assertEquals(List.of(), narrator(bank, 1)
				.narrate(EventAccount.bare(EVENT, UNTOLD, 200), KnowledgePool.EMPTY, 200, ART)));
	}

	/**
	 * The whole reason the pool is in the signature: one account, two tellers, and the one who may
	 * not name the king writes a sentence that does not.
	 */
	@Test
	void aKnowerWhoMayNotNameTheSubjectDrawsALineThatDoesNot() {
		withBank(bank -> {
			EventAccount account = new EventAccount(EVENT, TEST_EVENT, 200, List.of(
					EventAccount.Role.gated(EventAccount.SUBJECT, KING, LINEAGE)));

			assertEquals(Set.of("gate: somebody, in 200", "elapsed: 200, 0 years gone"),
					told(bank, account, KnowledgePool.EMPTY, 200, MANUAL),
					"an unlearned teller keeps the lines that name nobody and loses the rest");

			assertTrue(told(bank, account, KnowledgePool.EMPTY.with(LINEAGE.grant()), 200, MANUAL)
							.containsAll(Set.of("gate: the King, in 200", "gate: somebody, in 200")),
					"holding the flag opens the line that names him and keeps the one that does not");
		});
	}

	/**
	 * A slot the account never bound is unfillable exactly as a withheld one is. Otherwise a caller
	 * that simply had no site to give would put the text {@code [SITE]} on a page.
	 */
	@Test
	void aSlotNothingBoundIsNotDrawnEither() {
		withBank(bank -> {
			Set<String> told = told(bank, subject(200), KnowledgePool.EMPTY, 200, MANUAL);

			assertFalse(told.isEmpty());

			for (String sentence : told) {
				assertFalse(sentence.contains("["), "an unfilled slot reached a sentence: " + sentence);
			}
		});
	}

	/** Both dates a teller has: the year they believe it was, and how long ago that is to them. */
	@Test
	void theAccountsYearAndTheYearItIsToldInAreBothAvailable() {
		withBank(bank -> assertTrue(
				told(bank, EventAccount.bare(EVENT, TEST_EVENT, 200), KnowledgePool.EMPTY, 300, ART)
						.contains("elapsed: 200, 100 years gone")));
	}

	/** A book reworded every time it was opened would not be a book. */
	@Test
	void theSameKnowerAsksTwiceAndGetsTheSameWords() {
		withBank(bank -> {
			EventAccount account = subject(200);

			assertEquals(text(narrator(bank, 2).narrate(account, KnowledgePool.EMPTY, 240, MANUAL)),
					text(narrator(bank, 2).narrate(account, KnowledgePool.EMPTY, 240, MANUAL)));
		});
	}

	/** Repetition is the failure mode §2.3 names, and the cheapest form of it is saying it twice. */
	@Test
	void sentencesOfOneTellingAreDistinctAndBoundedByTheBank() {
		withBank(bank -> {
			List<String> told = text(narrator(bank, EVERYTHING)
					.narrate(EventAccount.bare(EVENT, TEST_EVENT, 200), KnowledgePool.EMPTY, 200, ART));

			assertEquals(told.size(), Set.copyOf(told).size(), "a line was told twice: " + told);
			assertTrue(told.size() < EVERYTHING,
					"a thin bank tells fewer sentences rather than repeating");
		});
	}

	@Test
	void nobodyNarratesAYearThatHasNotHappenedYet() {
		withBank(bank -> assertThrows(IllegalArgumentException.class, () -> narrator(bank, 1)
				.narrate(EventAccount.bare(EVENT, TEST_EVENT, 300), KnowledgePool.EMPTY, 200, ART)));
	}

	/** A role that shadowed the shared vocabulary would make one authored line mean two things. */
	@Test
	void aRoleMayNotShadowTheSharedVocabularyOrBeBoundTwice() {
		assertThrows(IllegalArgumentException.class, () -> EventAccount.Role.of("ADJ", KING));
		assertThrows(IllegalArgumentException.class, () -> EventAccount.Role.of("YEAR", KING));
		assertThrows(IllegalArgumentException.class, () -> EventAccount.Role.of("site", FORTRESS),
				"a token is uppercase or it is not a slot");
		assertThrows(IllegalArgumentException.class, () -> new EventAccount(EVENT, TEST_EVENT, 200,
				List.of(EventAccount.Role.of("SITE", FORTRESS), EventAccount.Role.of("SITE", KING))));
	}

	/**
	 * The authoring rule the shipped banks have to keep: a teller who can name nothing still has
	 * something to say. A bank of nothing but lines with slots in it goes silent for exactly the
	 * secondhand, half-informed author §2.3 is built around.
	 */
	@Test
	void everyShippedBankHasALineForATellerWhoCanNameNothing() {
		WordTables words = new LexiconWordTables(ShippedLexicon.load(), PaletteSet.UNRESTRICTED);

		ShippedTextSets.withShipped(sets -> {
			ProseBanks banks = ProseBanks.forEvents(sets);
			BankedNarrator narrator = new BankedNarrator(NAMES, words, sets, EVERYTHING);

			for (Identifier set : sets.names()) {
				if (!set.getPath().startsWith(ProseBanks.EVENT_CLASS + "/")) {
					continue;
				}

				// The set name read back as the type and register that address it: a bank nothing
				// can reach is dead weight, whatever is written in it.
				Addressed addressed = Addressed.of(set);
				TextSet bank = banks.bank(addressed.type(), addressed.register()).orElseThrow();
				EventAccount bare = EventAccount.bare(EVENT, addressed.type(), 200);
				List<String> vague =
						text(narrator.narrate(bare, KnowledgePool.EMPTY, 260, addressed.register()));

				assertEquals(set, bank.name(),
						"the bank a bare account of " + addressed.type() + " reaches");
				assertFalse(vague.isEmpty(),
						set + " has no line a teller who can name nobody could draw");

				// Everything bound, so every line of the bank is drawn and every slot in it is
				// filled. The equivalent check for the title sets is in TokenSubstituterTest, which
				// cannot reach these: their vocabulary is an account's, not a title's.
				List<String> full = text(narrator.narrate(everything(addressed.type(), 200),
						KnowledgePool.EMPTY, 260, addressed.register()));

				assertEquals(bank.size(), full.size(),
						set + " holds a line no account binding every shipped slot can fill — a "
								+ "mistyped token, or a slot the shipped accounts do not have");

				for (String sentence : full) {
					assertFalse(sentence.contains("["), set + " left a slot unfilled: " + sentence);
				}
			}
		});
	}

	/** A shipped bank's set name, read back as the type and register that address it. */
	private record Addressed(Identifier type, Identifier register) {
		static Addressed of(Identifier set) {
			String path = set.getPath().substring(ProseBanks.EVENT_CLASS.length() + 1);
			int split = path.indexOf('/');

			// No register in the path is the type's own bank, so any register at all reaches it.
			return split < 0
					? new Addressed(Identifier.fromNamespaceAndPath(set.getNamespace(), path), UNTOLD)
					: new Addressed(
							Identifier.fromNamespaceAndPath(set.getNamespace(), path.substring(0, split)),
							Identifier.fromNamespaceAndPath(set.getNamespace(), path.substring(split + 1)));
		}
	}

	/**
	 * An account binding every slot the shipped banks are written against — the convention stated
	 * in {@code event_prose/battle.txt}, asserted here so a bank that invents a fourth slot, or
	 * mistypes one of these three, fails the build rather than losing a line in silence.
	 */
	private static EventAccount everything(Identifier type, int year) {
		Binding fortress = new Binding.OfNoun(Identifier.parse("dwarfcraft:site_noun/fortress"),
				TextSet.keyOf("the Fortress"));

		return new EventAccount(EVENT, type, year, List.of(
				EventAccount.Role.of(EventAccount.SUBJECT, fortress),
				EventAccount.Role.of("FOE", fortress),
				EventAccount.Role.of("SITE", fortress)));
	}

	private static EventAccount subject(int year) {
		return new EventAccount(EVENT, TEST_EVENT, year,
				List.of(EventAccount.Role.of(EventAccount.SUBJECT, KING)));
	}

	private static BankedNarrator narrator(TextSets sets, int sentences) {
		return new BankedNarrator(NAMES, WordTables.NONE, sets, sentences);
	}

	/** Everything this teller could have said, which is what an assertion here is about. */
	private static Set<String> told(TextSets sets, EventAccount account, KnowledgePool knower,
			int year, Identifier register) {
		return Set.copyOf(text(narrator(sets, EVERYTHING).narrate(account, knower, year, register)));
	}

	private static List<String> text(List<Component> sentences) {
		return sentences.stream().map(Component::getString).toList();
	}

	/**
	 * Runs {@code body} against a pack holding one authored event type, on top of the shipped
	 * resources and through the real loader (§S11.1).
	 *
	 * <p>The lines differ in which slot they reach for, because which lines a teller can fill is
	 * what every test here is varying.
	 */
	private static void withBank(Consumer<TextSets> body) {
		Path text = root.resolve("data/dwarfcraft/dwarfcraft/text");

		write(text, "test_noun/subject.txt", List.of("the King", "the Fortress"));

		write(text, "event_prose/test_event.txt", List.of(
				"plain: [NAME] in [YEAR]",
				"gate: [NAME], in [YEAR]",
				"gate: somebody, in [YEAR]",
				"elapsed: [YEAR], [YEARS_AGO] years gone",
				"site: at [SITE]"));

		write(text, "event_prose/test_event/book_art.txt", List.of(
				"art: [NAME] in [YEAR]",
				"elapsed: [YEAR], [YEARS_AGO] years gone",
				"art: and that was the whole of it"));

		ShippedTextSets.with(List.of(TestPacks.SHIPPED, root), body);
	}

	@TempDir
	static Path root;

	private static void write(Path text, String file, List<String> lines) {
		try {
			Path target = text.resolve(file);
			Files.createDirectories(target.getParent());
			Files.write(target, lines);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
