package com.dwarfcraft.sim.recall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;
import com.dwarfcraft.sim.narrate.BankedNarrator;
import com.dwarfcraft.sim.narrate.EventAccount;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.WordTables;
import com.dwarfcraft.sim.title.Binding;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

/**
 * F2: a page written out of what its author believed, and not out of what happened (§2.3, §S12).
 *
 * <p>The other half of the done criterion is {@code NarratorReadsNoRecordTest}, which is what makes
 * these assertions mean anything: there is no second path from an event to a sentence, so an
 * account being wrong here is a book being wrong in the game.
 *
 * <p>Written against a shape and a bank this test ships, so an assertion can be an exact sentence.
 * The shipped ones get their own test below, and it is about whether the two files agree.
 */
class RecollectionTest {
	private static final RegionId REGION = new RegionId(UUID.nameUUIDFromBytes("f2".getBytes()));
	private static final EventId BATTLE = EventId.of(REGION, 1);

	private static final FigureId KING = FigureId.of(REGION, 1);
	private static final FigureId RIVAL = FigureId.of(REGION, 2);
	private static final SiteId FORTRESS = SiteId.of(REGION, 1);

	/** Two authors of the same century, differing only in what this test varies. */
	private static final HolderId ONE = HolderId.of(FigureId.of(REGION, 10));
	private static final HolderId OTHER = HolderId.of(FigureId.of(REGION, 11));

	private static final Identifier TEST_EVENT = Identifier.parse("dwarfcraft:test_event");
	private static final Identifier CHRONICLE = Identifier.parse("dwarfcraft:book_instruction");

	private static final KnowledgeFlags FLAGS = ShippedKnowledge.load();
	private static final Identifier WAR_ANNALS =
			Identifier.parse("dwarfcraft:history/lineage/war_annals");
	private static final KnowledgeFlag ANNALS = FLAGS.flag(WAR_ANNALS).orElseThrow();

	/** More sentences than the bank holds, so a telling is the whole of what the teller could say. */
	private static final int EVERYTHING = 99;

	private static final Identifier TEST_NOUNS = Identifier.parse("dwarfcraft:test_noun/subject");
	private static final NameRenderer NAMES = name -> "a name";

	/** Nouns for the three participants, so an assertion reads the way the sentence does. */
	private static final Map<SimId, Binding> NAMEABLE = Map.of(
			KING, new Binding.OfNoun(TEST_NOUNS, TextSet.keyOf("the King")),
			RIVAL, new Binding.OfNoun(TEST_NOUNS, TextSet.keyOf("the Rival")),
			FORTRESS, new Binding.OfNoun(TEST_NOUNS, TextSet.keyOf("the Fortress")));

	private static final Subjects SUBJECTS = who -> Optional.ofNullable(NAMEABLE.get(who));

	/** An author nobody has told anything writes about something else. */
	@Test
	void aHolderWhoHasHeardNothingHasNoAccount() {
		withWorld((recall, beliefs) ->
				assertEquals(Optional.empty(), recall.recall(BATTLE, ONE, beliefs),
						"an author with no belief about an event must not get an account of it; the "
								+ "alternative is a page filled in from the record"));
	}

	/**
	 * <b>The F2 criterion.</b> One event, one belief about it, two authors — and the one who never
	 * read the war annals cannot name the other side, so their account of it does not.
	 *
	 * <p>Both halves are asserted: the account is a different account (the roles the pool lets each
	 * speak differ), and the prose that comes out of it is different prose. The second is what a
	 * player sees; the first is why.
	 */
	@Test
	void twoAuthorsWithDifferentPoolsWriteDifferentAccountsOfOneEvent() {
		withWorld((recall, beliefs) -> {
			beliefs.hear(fought().heldBy(BATTLE, HolderId.common(), 200));

			EventAccount account = recall.recall(BATTLE, ONE, beliefs).orElseThrow();

			KnowledgePool read = KnowledgePool.EMPTY.with(ANNALS.grant());
			KnowledgePool unread = KnowledgePool.EMPTY;

			assertEquals(Set.of(EventAccount.SUBJECT, "FOE", "SITE"),
					account.speakableBy(read).keySet());
			assertEquals(Set.of(EventAccount.SUBJECT, "SITE"),
					account.speakableBy(unread).keySet(),
					"the unread author holds the same belief and can still not name the other side");

			ShippedTextSets.with(List.of(TestPacks.SHIPPED, root), sets -> {
				Set<String> scholar = told(sets, account, read, 260);
				Set<String> layman = told(sets, account, unread, 260);

				assertNotEquals(scholar, layman);
				assertTrue(scholar.contains("the King met the Rival at the Fortress in 200"));
				assertTrue(scholar.containsAll(layman),
						"the unread author's lines are a subset: a pool takes lines away, it does "
								+ "not swap them for others");

				for (String sentence : layman) {
					assertFalse(sentence.contains("the Rival"),
							"an author who never read the annals named the other side: " + sentence);
				}
			});
		});
	}

	/**
	 * The other axis, and the one D3 exists for: two authors who believe different things about one
	 * event write different accounts of it, dated by what each of them believes.
	 *
	 * <p>The stale author here is not stale because their claim is old — it is stale because they
	 * were told a version that had already drifted. Nothing stores when either of them heard it
	 * (§S12.1), so the two accounts differ in the year of the <em>event</em> and in nothing else.
	 */
	@Test
	void twoAuthorsWhoBelieveDifferentThingsWriteDifferentAccounts() {
		withWorld((recall, beliefs) -> {
			beliefs.hear(fought().heldBy(BATTLE, ONE, 200));
			beliefs.hear(Testimony.of(TEST_EVENT).naming("SITE", FORTRESS)
					.heldBy(BATTLE, OTHER, 197), 240);

			EventAccount first = recall.recall(BATTLE, ONE, beliefs).orElseThrow();
			EventAccount second = recall.recall(BATTLE, OTHER, beliefs).orElseThrow();

			assertEquals(200, first.year());
			assertEquals(197, second.year(), "an account is dated by the year its holder believes "
					+ "the event happened in, never by when they were told (D3)");
			assertEquals(Set.of("SITE"), second.speakableBy(KnowledgePool.EMPTY).keySet(),
					"the second author heard a thinner version and can name only where it was");
			assertNotEquals(first, second);
		});
	}

	/**
	 * An author with no version of their own writes what everyone has heard — and stops as soon as
	 * they are told something fresher. Composition, not a copy: nothing was written under them until
	 * they were told, and the prior went on being what they said in the meantime.
	 */
	@Test
	void anAuthorWithNoVersionOfTheirOwnWritesWhatEveryoneHasHeard() {
		withWorld((recall, beliefs) -> {
			beliefs.hear(fought().heldBy(BATTLE, HolderId.common(), 200));

			assertEquals(200, recall.recall(BATTLE, ONE, beliefs).orElseThrow().year());
			assertTrue(beliefs.claimsBy(ONE).isEmpty(),
					"reading the prior must not file a claim under the reader");

			beliefs.hear(fought().heldBy(BATTLE, ONE, 204), 260);

			assertEquals(204, recall.recall(BATTLE, ONE, beliefs).orElseThrow().year());
			assertEquals(200, recall.recall(BATTLE, OTHER, beliefs).orElseThrow().year(),
					"one author learning something later does not move what everyone has heard");
		});
	}

	/**
	 * A participant nothing can name is not bound, and neither is a slot this event type does not
	 * declare. Both are absences the sentence widens over rather than holes in the page.
	 */
	@Test
	void aParticipantNothingCanNameIsSimplyNotInTheAccount() {
		withWorld((recall, beliefs) -> {
			beliefs.hear(fought().naming("SITE", SiteId.of(REGION, 99)).heldBy(BATTLE, ONE, 200));

			EventAccount account = recall.recall(BATTLE, ONE, beliefs).orElseThrow();

			assertEquals(Set.of(EventAccount.SUBJECT, "FOE"),
					account.speakableBy(KnowledgePool.EMPTY.with(ANNALS.grant())).keySet(),
					"a site in a region nobody can resolve leaves the slot unbound");

			ShippedTextSets.with(List.of(TestPacks.SHIPPED, root), sets -> {
				for (String sentence : told(sets, account, KnowledgePool.EMPTY, 260)) {
					assertFalse(sentence.contains("["), "an unfilled slot reached a page: " + sentence);
				}
			});
		});
	}

	/** A belief written down and read back is the same belief, and a slot named twice is refused. */
	@Test
	void testimonyRoundTripsAndRefusesASlotNamedTwice() {
		Testimony held = fought();

		assertEquals(held, Testimony.CODEC
				.parse(JsonOps.INSTANCE,
						Testimony.CODEC.encodeStart(JsonOps.INSTANCE, held).getOrThrow())
				.getOrThrow());

		assertTrue(Testimony.CODEC.parse(JsonOps.INSTANCE,
						JsonParser.parseString("""
								{"type": "dwarfcraft:test_event", "roles": [
									{"role": "FOE", "who": {"kind": "FIGURE", "uuid": "%s"}},
									{"role": "FOE", "who": {"kind": "FIGURE", "uuid": "%s"}}]}"""
								.formatted(RIVAL.uuid(), KING.uuid())))
				.error().isPresent(),
				"a slot named twice is a file two writers disagreed about, and keeping the second "
						+ "would put somebody in a battle on the strength of list order");
	}

	/**
	 * The shipped halves have to agree. A slot declared for an event type that no line of its bank
	 * reaches for is a gate nobody will ever notice is there; a bank with no shape beside it is an
	 * event whose participants can never be named, whatever its lines ask for.
	 *
	 * <p>This is the comment at the top of {@code event_prose/battle.txt} turned into a check. It
	 * was a convention when the banks shipped and there was nothing to enforce it against.
	 */
	@Test
	void everyShippedEventTypeHasABankAndAShapeThatAgree() {
		EventShapes shapes = ShippedEventShapes.load();

		assertFalse(shapes.ids().isEmpty(), "no shipped event shapes; the scan below asserts nothing");

		ShippedTextSets.withShipped(sets -> {
			for (Identifier type : shapes.ids()) {
				TextSet bank = sets.get(Identifier.fromNamespaceAndPath(type.getNamespace(),
						"event_prose/" + type.getPath()))
						.orElseThrow(() -> new AssertionError(type + " declares slots but ships no "
								+ "sentence bank; nothing can ever tell one of these events"));

				String lines = String.join("\n", bank.lines());

				for (EventShape.Slot slot : shapes.shape(type).orElseThrow().slots()) {
					// [SUBJECT] is reached as [NAME] — the two are one slot written two ways, and
					// the banks are written in the shared vocabulary.
					String token = slot.token().equals(EventAccount.SUBJECT) ? "NAME" : slot.token();

					assertTrue(lines.contains("[" + token + "]"),
							type + " declares the slot [" + slot.token() + "], which no line of its "
									+ "bank reaches for");
				}
			}
		});
	}

	/** The battle this test's authors are all writing about, as somebody who saw all of it has it. */
	private static Testimony fought() {
		return Testimony.of(TEST_EVENT)
				.naming(EventAccount.SUBJECT, KING)
				.naming("FOE", RIVAL)
				.naming("SITE", FORTRESS);
	}

	/** Everything this teller could have said, which is what an assertion here is about. */
	private static Set<String> told(TextSets sets, EventAccount account, KnowledgePool knower,
			int year) {
		List<Component> sentences = new BankedNarrator(NAMES, WordTables.NONE, sets, EVERYTHING)
				.narrate(account, knower, year, CHRONICLE);

		return sentences.stream().map(Component::getString).collect(Collectors.toSet());
	}

	/**
	 * Runs {@code body} against a world holding one authored event type — its slots, its sentences
	 * and the nouns its participants are named from — and an empty belief ledger.
	 *
	 * <p>The shipped pack is underneath because the gate this shape declares is a shipped knowledge
	 * flag, and the loader refuses a gate no pack declares.
	 */
	private void withWorld(BiConsumer<Recollection, ClaimLedger> body) {
		Path data = root.resolve("data/dwarfcraft/dwarfcraft");

		write(data, "event_shape/test_event.json", List.of("""
				{
					"roles": [
						{ "token": "SUBJECT" },
						{ "token": "FOE", "requires": "%s" },
						{ "token": "SITE" }
					]
				}""".formatted(WAR_ANNALS)));

		write(data, "text/test_noun/subject.txt", List.of("the King", "the Rival", "the Fortress"));

		write(data, "text/event_prose/test_event.txt", List.of(
				"[NAME] met [FOE] at [SITE] in [YEAR]",
				"[NAME] was at [SITE] in [YEAR]",
				"[NAME] fought in [YEAR]",
				"there was fighting in [YEAR], [YEARS_AGO] years gone"));

		EventShapes shapes = ShippedEventShapes.load(List.of(TestPacks.SHIPPED, root));

		body.accept(new Recollection(shapes, FLAGS, SUBJECTS),
				new ClaimLedger(new ClaimLedgerData()));
	}

	@TempDir
	Path root;

	private static void write(Path data, String file, List<String> lines) {
		try {
			Path target = data.resolve(file);
			Files.createDirectories(target.getParent());
			Files.write(target, lines);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
