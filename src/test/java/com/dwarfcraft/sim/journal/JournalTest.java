package com.dwarfcraft.sim.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.claim.ClaimSubject;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.claim.Place;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.KnowledgePoolData;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;
import com.dwarfcraft.sim.work.ContentForms;
import com.dwarfcraft.sim.work.ContentReference;
import com.dwarfcraft.sim.work.Judgement;
import com.dwarfcraft.sim.work.Reading;
import com.dwarfcraft.sim.work.ReadershipData;
import com.dwarfcraft.sim.work.ReferenceRole;
import com.dwarfcraft.sim.work.ReferenceTarget;
import com.dwarfcraft.sim.work.ShippedContentForms;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * E1's done-criteria: nothing closes, a contradiction appends, and neither half can be lost.
 *
 * <p>Every flag comes off the loaded tree and every form off the loaded taxonomy, as
 * {@code ReadingTest}'s do: a rule proved against a hand-built table is a rule that holds in a world
 * the shipped data does not describe.
 */
class JournalTest {
	private static final KnowledgeFlags FLAGS = ShippedKnowledge.load();
	private static final ContentForms FORMS = ShippedContentForms.load();

	private static final RegionId REGION = RegionId.of(0x5EED_0000_0000_00E1L, 3, -7);
	private static final SiteId SITE = SiteId.of(REGION, 1);

	private static final FigureId READER = FigureId.of(REGION, 1);
	private static final FigureId CHRONICLER = FigureId.of(REGION, 2);
	private static final FigureId VILLAGER = FigureId.of(REGION, 3);
	private static final FigureId THE_TOWER = FigureId.of(REGION, 4);

	private static final Identifier MANUAL = Identifier.parse("dwarfcraft:manual");
	private static final Identifier LETTER = Identifier.parse("dwarfcraft:letter");
	private static final Identifier OVERWORLD = Identifier.parse("minecraft:overworld");

	private static final KnowledgeFlag BONE_SETTING = flag("dwarfcraft:medicine/surgery/bone_setting");
	private static final KnowledgeFlag CONIC_SECTIONS =
			flag("dwarfcraft:mathematics/geometry/conic_sections");

	/** Where the tower is said to be, by whoever is doing the saying. */
	private static final ClaimSubject<Place> WHERE = ClaimTypes.LOCATION.about(THE_TOWER);

	private static final Place PAST_THE_EASTERN_RANGE = new Place(OVERWORLD, new BlockPos(2400, 70, 90));
	private static final Place THE_RIVER_MOUTH = new Place(OVERWORLD, new BlockPos(-800, 63, 1200));

	/**
	 * The rule the whole thing exists under (§2.5). A chronicle says the tower stood past the range;
	 * a living villager says it is at the river mouth. <b>Two entries, both intact, in the order they
	 * were learned</b> — the second did not find the first and correct it, because there is no code
	 * anywhere that could.
	 */
	@Test
	void learningSomethingContradictoryAppendsRatherThanCorrecting() {
		JournalData journal = new JournalData();
		ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());

		Hearing.hear(READER, said(CHRONICLER, PAST_THE_EASTERN_RANGE, 1043), 1043, beliefs, journal);
		Hearing.hear(READER, said(VILLAGER, THE_RIVER_MOUTH, 1200), 1200, beliefs, journal);

		List<Acquisition> told = journal.about(READER, THE_TOWER);

		assertEquals(2, told.size(), "the second account replaced the first");
		assertEquals(List.of(PAST_THE_EASTERN_RANGE, THE_RIVER_MOUTH),
				told.stream().map(entry -> entry.claimed().orElseThrow().asserted()).toList(),
				"in the order they were learned, with nothing reconciled");
		assertEquals(List.of(HolderId.of(CHRONICLER), HolderId.of(VILLAGER)),
				told.stream().map(Acquisition::source).toList(), "each entry carries its own source");
		assertEquals(List.of(1043, 1200), told.stream().map(Acquisition::asOf).toList(),
				"and its own date");
	}

	/**
	 * The same, in the direction that makes an auto-correcting journal tempting: the fresher account
	 * is heard <em>first</em>, so the belief ledger declines the older one as stale gossip. The
	 * journal writes it down anyway — an entry records that somebody said a thing, not that it won.
	 */
	@Test
	void anAccountTheBeliefLedgerDeclinesIsStillJournalled() {
		JournalData journal = new JournalData();
		ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());

		Hearing.hear(READER, said(VILLAGER, THE_RIVER_MOUTH, 1200), 1200, beliefs, journal);
		Hearing.hear(READER, said(CHRONICLER, PAST_THE_EASTERN_RANGE, 1043), 1200, beliefs, journal);

		assertEquals(THE_RIVER_MOUTH, beliefs.belief(HolderId.of(READER), WHERE).orElseThrow()
				.asserted(), "stale gossip overwrote a fresher belief");
		assertEquals(2, journal.about(READER, THE_TOWER).size(),
				"the journal recorded only what the belief layer accepted, which is a verdict (§2.6)");
	}

	/** What the listener now believes is theirs; what the journal shows is still the source's. */
	@Test
	void hearingFilesTheListenersOwnBeliefAndCreditsTheSource() {
		JournalData journal = new JournalData();
		ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());

		Hearing.hear(READER, said(CHRONICLER, PAST_THE_EASTERN_RANGE, 1043), 1100, beliefs, journal);

		assertEquals(PAST_THE_EASTERN_RANGE,
				beliefs.belief(HolderId.of(READER), WHERE).orElseThrow().asserted(),
				"the listener came away believing nothing");
		assertEquals(HolderId.of(READER),
				beliefs.belief(HolderId.of(READER), WHERE).orElseThrow().holder(),
				"the listener's belief was filed under the person who told them, so the ledger now "
						+ "answers for the speaker whenever anyone asks the listener");

		Acquisition entry = journal.entries(READER).getFirst();
		assertEquals(HolderId.of(CHRONICLER), entry.source(), "the journal credited the listener");
		assertEquals(1043, entry.asOf(), "the entry took the year it was heard, not the year it is "
				+ "about (§S12.4)");
	}

	/** A journal citing its owner as the authority for everything in it says nothing at all. */
	@Test
	void aFigureCannotBeTheSourceOfTheirOwnEntry() {
		assertThrows(IllegalArgumentException.class, () -> new Acquisition.Asserted(READER,
				new Claim<>(WHERE, PAST_THE_EASTERN_RANGE, 1043, HolderId.of(READER))));
	}

	/**
	 * §2.5's other channel. Reading a book journals the work, its composition year and what it
	 * taught — and the reading path is what does it, so nothing has to remember to.
	 */
	@Test
	void readingWritesAnEntryCarryingTheWorksOwnDate() {
		JournalData journal = new JournalData();
		WrittenContent chronicle = manual(1, BONE_SETTING, 1043);

		Reading.read(READER, chronicle, FORMS, new KnowledgePoolData(), new ReadershipData(), journal);

		Acquisition.Taught entry = (Acquisition.Taught) journal.entries(READER).getFirst();
		assertEquals(chronicle.id(), entry.work());
		assertEquals(1043, entry.asOf(), "the entry is dated by something other than the title page");
		assertEquals(List.of(BONE_SETTING.grant()), entry.taught());
		assertEquals(HolderId.of(chronicle.id()), entry.source(), "a book is a source like any other");
	}

	/**
	 * The coupling this store exists to avoid. A letter is not bookkept — no readership row, by
	 * design (§2.5) — and it teaches exactly as much as a treatise does. The journal is gated on
	 * <b>nothing</b>, so a fact learned from a letter still knows where it came from; if it were a
	 * view over readership, this is the fact that would be held with no source attached.
	 */
	@Test
	void aWorkWithNoReadingPublicStillLeavesAnEntry() {
		JournalData journal = new JournalData();
		ReadershipData readership = new ReadershipData();
		WrittenContent posted = work(2, LETTER, 1102, ContentReference.teaching(
				ReferenceTarget.of(BONE_SETTING), ReferenceRole.SUBJECT, BONE_SETTING.grant()));

		Reading.read(READER, posted, FORMS, new KnowledgePoolData(), readership, journal);

		assertEquals(0, readership.size(), "a letter has no reading public (§2.5)");
		assertEquals(1, journal.entries(READER).size(),
				"a letter taught something and left no record of having taught it");
	}

	/** A work that asserts nothing has no entry to make: the journal records claims, not visits. */
	@Test
	void readingAWorkThatTeachesNothingWritesNothing() {
		JournalData journal = new JournalData();

		Reading.read(READER, work(3, MANUAL, 1102, new ContentReference(
				new ReferenceTarget.OfEntity(SITE), ReferenceRole.SUBJECT)),
				FORMS, new KnowledgePoolData(), new ReadershipData(), journal);

		assertTrue(journal.entries(READER).isEmpty());
		assertEquals(0, journal.size());
	}

	/**
	 * Re-reading is one source, not two agreeing ones — which matters because corroboration is a
	 * signal the player reads off the entry count (§2.6), and because a journal that grew on an
	 * action a player can repeat freely would grow without bound.
	 */
	@Test
	void readingTheSameBookTwiceIsOneEntry() {
		JournalData journal = new JournalData();
		WrittenContent manual = manual(1, BONE_SETTING, 1043);

		Reading.read(READER, manual, FORMS, new KnowledgePoolData(), new ReadershipData(), journal);
		Reading.read(READER, manual, FORMS, new KnowledgePoolData(), new ReadershipData(), journal);

		assertEquals(1, journal.entries(READER).size());
		assertFalse(journal.record(journal.entries(READER).getFirst()),
				"nothing was new the second time");
	}

	/** Two works teaching the same thing are two entries. That is what corroboration is. */
	@Test
	void twoSourcesForOneFactAreTwoEntries() {
		JournalData journal = new JournalData();
		KnowledgePoolData pools = new KnowledgePoolData();

		Reading.read(READER, manual(1, BONE_SETTING, 1043), FORMS, pools, new ReadershipData(), journal);
		Reading.read(READER, manual(2, BONE_SETTING, 1200), FORMS, pools, new ReadershipData(), journal);

		assertEquals(2, journal.entries(READER).size());
		assertEquals(1, pools.pool(READER).size(),
				"one fact, learned twice — the pool is the wrong place to count sources");
	}

	/** One journal per person: what you were told is not what the person beside you was told. */
	@Test
	void entriesAreKeptPerLearner() {
		JournalData journal = new JournalData();

		Reading.read(READER, manual(1, BONE_SETTING, 1043), FORMS, new KnowledgePoolData(),
				new ReadershipData(), journal);

		assertEquals(1, journal.entries(READER).size());
		assertTrue(journal.entries(VILLAGER).isEmpty(),
				"someone who has been told nothing has an empty journal, not a failed lookup");
	}

	/**
	 * The stored half. Notes hang off the figure rather than off an item or an entry, so they
	 * survive the death, the lost inventory and the sold book — and the entry that prompted one is
	 * not rewritten to carry it, which is what would make an entry mutable.
	 */
	@Test
	void notesArePerFigureAndAppendOnly() {
		JournalData journal = new JournalData();

		journal.write(new JournalNote(READER, 1204, "the chronicler and the villager cannot both be right"));
		journal.write(new JournalNote(READER, 1206, "asked at the river mouth. nothing there"));
		journal.write(new JournalNote(VILLAGER, 1206, "a stranger came asking about the tower"));

		assertEquals(2, journal.notes(READER).size());
		assertEquals(1204, journal.notes(READER).getFirst().writtenYear());
		assertEquals(1, journal.notes(VILLAGER).size(), "notes leaked between people");
		assertThrows(IllegalArgumentException.class, () -> new JournalNote(READER, 1204, "  "));
	}

	/** A note is what a person typed. Over-long is refused, never trimmed to fit. */
	@Test
	void anOverLongNoteIsRefusedRatherThanCut() {
		String tooLong = "x".repeat(JournalNote.TEXT_LIMIT + 1);

		IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
				() -> new JournalNote(READER, 1204, tooLong));
		assertTrue(thrown.getMessage().contains("refused"), thrown.getMessage());
	}

	/**
	 * Neither half can be lost. Both survive a save in one file, and an unchanged journal re-encodes
	 * to identical bytes — so nothing here is rewritten by the act of being loaded.
	 */
	@Test
	void bothHalvesSurviveASaveTogether() {
		JournalData journal = new JournalData();
		ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());

		Reading.read(READER, manual(1, BONE_SETTING, 1043), FORMS, new KnowledgePoolData(),
				new ReadershipData(), journal);
		Hearing.hear(READER, said(VILLAGER, THE_RIVER_MOUTH, 1200), 1200, beliefs, journal);
		journal.write(new JournalNote(READER, 1204, "the villager says the river mouth"));

		JournalData reloaded = JournalData.CODEC.parse(NbtOps.INSTANCE, encode(journal)).getOrThrow();

		assertEquals(journal.entries(READER), reloaded.entries(READER), "entries did not survive");
		assertEquals(journal.notes(READER), reloaded.notes(READER), "notes did not survive");
		assertEquals(encode(journal), encode(reloaded), "an unchanged journal re-encoded differently");
	}

	/** The acquisition year gates and is then discarded — D3's rule, kept on the uniform path. */
	@Test
	void theYearSomethingWasLearnedIsNeverPersisted() {
		JournalData journal = new JournalData();
		ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());

		Hearing.hear(READER, said(CHRONICLER, PAST_THE_EASTERN_RANGE, 1043), 1777, beliefs, journal);

		assertFalse(encode(journal).toString().contains("1777"), "the year it was heard was persisted");
		assertTrue(encode(journal).toString().contains("1043"), "the year it is about was not");
	}

	/** News cannot arrive before the thing it is about, and a refusal writes nothing either way. */
	@Test
	void anImpossibleAcquisitionThrowsBeforeAnythingIsWritten() {
		JournalData journal = new JournalData();
		ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());

		assertThrows(IllegalArgumentException.class, () -> Hearing.hear(READER,
				said(CHRONICLER, PAST_THE_EASTERN_RANGE, 1200), 1043, beliefs, journal));

		assertEquals(0, journal.size(), "an entry was written for news that could not have arrived");
	}

	/** Two branches learned from one book are one act of consulting one source, not two. */
	@Test
	void oneReadingIsOneEntryHoweverMuchItTaught() {
		JournalData journal = new JournalData();
		WrittenContent treatise = work(4, MANUAL, 1043,
				ContentReference.teaching(ReferenceTarget.of(BONE_SETTING), ReferenceRole.SUBJECT,
						BONE_SETTING.grant()),
				ContentReference.teaching(ReferenceTarget.of(CONIC_SECTIONS), ReferenceRole.SUBJECT,
						CONIC_SECTIONS.grant()));

		Reading.read(READER, treatise, FORMS, new KnowledgePoolData(), new ReadershipData(), journal);

		Acquisition.Taught entry = (Acquisition.Taught) journal.entries(READER).getFirst();
		assertEquals(1, journal.entries(READER).size());
		assertEquals(2, entry.taught().size(), "one source came back looking like two agreeing ones");
	}

	/** A grant list is normalised, so two rows that taught the same things are the same row. */
	@Test
	void whatWasTaughtIsNormalisedSoDuplicateEntriesCollapse() {
		WorkId work = WorkId.of(REGION, 9);
		Acquisition.Taught once = new Acquisition.Taught(READER, work, 1043,
				List.of(BONE_SETTING.grant(), CONIC_SECTIONS.grant()));
		Acquisition.Taught again = new Acquisition.Taught(READER, work, 1043,
				List.of(CONIC_SECTIONS.grant(), BONE_SETTING.grant(), BONE_SETTING.grant()));

		assertEquals(once, again);
		assertThrows(IllegalArgumentException.class,
				() -> new Acquisition.Taught(READER, work, 1043, List.of()));
	}

	/** One source's two statements about different years are two things said, and both are kept. */
	@Test
	void oneSourceSpeakingTwiceAboutDifferentYearsIsTwoEntries() {
		JournalData journal = new JournalData();
		ClaimLedger beliefs = new ClaimLedger(new ClaimLedgerData());

		Hearing.hear(READER, said(CHRONICLER, PAST_THE_EASTERN_RANGE, 1043), 1200, beliefs, journal);
		Hearing.hear(READER, said(CHRONICLER, PAST_THE_EASTERN_RANGE, 1100), 1200, beliefs, journal);

		assertEquals(2, journal.about(READER, THE_TOWER).size());
		assertNotEquals(journal.entries(READER).getFirst(), journal.entries(READER).getLast());
	}

	private static Claim<Place> said(FigureId speaker, Place place, int asOf) {
		return new Claim<>(WHERE, place, asOf, HolderId.of(speaker));
	}

	private static WrittenContent manual(int ordinal, KnowledgeFlag about, int composedYear) {
		return work(ordinal, MANUAL, composedYear, ContentReference.teaching(
				ReferenceTarget.of(about), ReferenceRole.SUBJECT, about.grant()));
	}

	private static WrittenContent work(int ordinal, Identifier form, int composedYear,
			ContentReference... refs) {
		return new WrittenContent(WorkId.of(REGION, ordinal), Optional.empty(),
				Optional.of(CHRONICLER), form, List.of(refs), SITE, composedYear,
				new Judgement(40));
	}

	private static Tag encode(JournalData journal) {
		return JournalData.CODEC.encodeStart(NbtOps.INSTANCE, journal).getOrThrow();
	}

	private static KnowledgeFlag flag(String id) {
		return FLAGS.flag(Identifier.parse(id)).orElseThrow();
	}
}
