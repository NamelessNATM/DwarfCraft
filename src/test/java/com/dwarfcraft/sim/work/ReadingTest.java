package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.journal.JournalData;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.knowledge.KnowledgePoolData;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * D2's done-criterion: what reading does, and what it is not allowed to depend on.
 *
 * <p>Every flag comes off the loaded tree and every form off the loaded taxonomy, for the reason
 * the grant tests do it: a rule proved against a hand-built table is a rule that holds in a world
 * the shipped data does not describe.
 */
class ReadingTest {
	private static final KnowledgeFlags FLAGS = ShippedKnowledge.load();
	private static final ContentForms FORMS = ShippedContentForms.load();

	private static final RegionId REGION = new RegionId(UUID.nameUUIDFromBytes("d2".getBytes()));
	private static final SiteId SITE = SiteId.of(REGION, 1);
	private static final FigureId READER = FigureId.of(REGION, 1);
	private static final FigureId OTHER_READER = FigureId.of(REGION, 2);
	private static final FigureId SURGEON = FigureId.of(REGION, 3);

	private static final Identifier MANUAL = id("dwarfcraft:manual");
	private static final Identifier LETTER = id("dwarfcraft:letter");
	private static final Identifier CHRONICLE = id("dwarfcraft:chronicle");

	private static final KnowledgeFlag BONE_SETTING = flag("dwarfcraft:medicine/surgery/bone_setting");
	private static final KnowledgeFlag CONIC_SECTIONS =
			flag("dwarfcraft:mathematics/geometry/conic_sections");

	/**
	 * The sentence the whole grant mechanism exists to make true (§2.5). Same form, same shelf, and
	 * what you come away with is what the book was about — which is only possible because the
	 * payload is on the references and nothing about a Manual says what Manuals teach.
	 */
	@Test
	void twoManualsAboutDifferentSubjectsGrantDifferentThings() {
		KnowledgePoolData pools = new KnowledgePoolData();
		ReadershipData readership = new ReadershipData();

		Reading.read(READER, manual(1, BONE_SETTING), FORMS, pools, readership, journal());
		Reading.read(OTHER_READER, manual(2, CONIC_SECTIONS), FORMS, pools, readership, journal());

		assertEquals(List.of(BONE_SETTING), pools.pool(READER).flags(FLAGS));
		assertEquals(List.of(CONIC_SECTIONS), pools.pool(OTHER_READER).flags(FLAGS));
	}

	/** And two subjects in one work are two branches in one pool, which is what a pool is for. */
	@Test
	void onePersonAccumulatesAcrossWorksAndBranches() {
		KnowledgePoolData pools = new KnowledgePoolData();
		ReadershipData readership = new ReadershipData();

		Reading.read(SURGEON, manual(1, BONE_SETTING), FORMS, pools, readership, journal());
		Reading.read(SURGEON, manual(2, CONIC_SECTIONS), FORMS, pools, readership, journal());

		assertEquals(Set.of(BONE_SETTING, CONIC_SECTIONS), Set.copyOf(pools.pool(SURGEON).flags(FLAGS)),
				"two branches, one pool");
		assertTrue(pools.pool(SURGEON).holds(BONE_SETTING));
		assertEquals(1, pools.size(), "one reader, one pool");
	}

	/**
	 * The role gate, as a reader asks it. A work names its cast and its narrator; being in a story
	 * is not the story asserting anything about you, so nothing is learned from it.
	 */
	@Test
	void onlyReferencesInGrantingRolesTeach() {
		KnowledgePoolData pools = new KnowledgePoolData();

		Reading.read(READER, work(1, MANUAL, new ContentReference(
				new ReferenceTarget.OfEntity(SITE), ReferenceRole.CHARACTER)),
				FORMS, pools, new ReadershipData(), journal());

		assertTrue(pools.pool(READER).isEmpty(), "being in a story teaches the reader nothing");
	}

	/**
	 * C5e: reading enrols. A bookkept work that teaches nothing still leaves its reader with a
	 * record — present and empty — because having read published literature is what the world has
	 * heard of you for, and §2.4 composes on the record rather than on what is in it. DF gets this
	 * by keeping readership inside the profile; our split has to do it here.
	 */
	@Test
	void aWorkThatTeachesNothingStillEnrolsItsReader() {
		KnowledgePoolData pools = new KnowledgePoolData();

		Reading.read(READER, work(1, MANUAL, new ContentReference(
				new ReferenceTarget.OfEntity(SITE), ReferenceRole.SUBJECT)),
				FORMS, pools, new ReadershipData(), journal());

		assertEquals(Optional.of(KnowledgePool.EMPTY), pools.record(READER),
				"they learned nothing and are still somebody the world holds a record for");
		assertTrue(pools.pool(READER).isEmpty());
	}

	/**
	 * And on the same condition as readership, not on a second one: a form with no reading public
	 * admits nobody to writing either (§2.5).
	 */
	@Test
	void anUnbookkeptFormEnrolsNobody() {
		KnowledgePoolData pools = new KnowledgePoolData();

		Reading.read(READER, work(1, LETTER, new ContentReference(
				new ReferenceTarget.OfEntity(SITE), ReferenceRole.SUBJECT)),
				FORMS, pools, new ReadershipData(), journal());

		assertTrue(pools.record(READER).isEmpty(), "a letter has no reading public (§2.5)");
	}

	/**
	 * And the same gate at the other end: a payload on a role that does not grant is refused where
	 * it is written, not carried to a reading that would ignore it (§2.4).
	 */
	@Test
	void aPayloadOnANonGrantingRoleIsRefusedWhenTheReferenceIsBuilt() {
		ReferenceTarget target = ReferenceTarget.of(BONE_SETTING);

		IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
				() -> ContentReference.teaching(target, ReferenceRole.CHARACTER,
						BONE_SETTING.grant()));

		assertTrue(thrown.getMessage().contains("character"), thrown.getMessage());
		assertTrue(ContentReference.teaching(target, ReferenceRole.SUBJECT, BONE_SETTING.grant())
				.taught().isPresent(), "the same payload in a granting role is ordinary");
	}

	/**
	 * §2.5, stated as plainly as it can be tested: the form decides bookkeeping and <em>only</em>
	 * bookkeeping. A letter carrying a granting reference teaches exactly what a manual carrying it
	 * teaches; the difference between them is one row in one table.
	 */
	@Test
	void formDecidesWhetherReadershipIsBookkeptAndNothingElse() {
		KnowledgePoolData pools = new KnowledgePoolData();
		ReadershipData readership = new ReadershipData();

		WrittenContent published = manual(1, BONE_SETTING);
		WrittenContent posted = work(2, LETTER, ContentReference.teaching(
				ReferenceTarget.of(BONE_SETTING), ReferenceRole.SUBJECT, BONE_SETTING.grant()));

		Reading.read(READER, published, FORMS, pools, readership, journal());
		Reading.read(OTHER_READER, posted, FORMS, pools, readership, journal());

		assertEquals(pools.pool(READER), pools.pool(OTHER_READER),
				"the form changed what was learned, which is the one thing it may not do");

		assertTrue(readership.hasRead(READER, published.id()));
		assertFalse(readership.hasRead(OTHER_READER, posted.id()),
				"a letter has no reading public (§2.5)");
		assertEquals(1, readership.size());
	}

	/** A form a pack has since dropped is still something somebody read. Absence never repairs. */
	@Test
	void aWorkWhoseFormNoPackShipsIsStillBookkept() {
		ReadershipData readership = new ReadershipData();
		WrittenContent saga = work(1, id("dwarfcraft:saga"), new ContentReference(
				new ReferenceTarget.OfEntity(SITE), ReferenceRole.SUBJECT));

		Reading.read(READER, saga, FORMS, new KnowledgePoolData(), readership, journal());

		assertTrue(readership.hasRead(READER, saga.id()));
	}

	/** Reading is a state, not an act: the second time through changes nothing anywhere. */
	@Test
	void readingTwiceIsReadingOnce() {
		KnowledgePoolData pools = new KnowledgePoolData();
		ReadershipData readership = new ReadershipData();
		WrittenContent manual = manual(1, BONE_SETTING);

		Reading.read(READER, manual, FORMS, pools, readership, journal());
		Reading.read(READER, manual, FORMS, pools, readership, journal());

		assertEquals(1, readership.size());
		assertEquals(1, pools.pool(READER).size());
		assertFalse(pools.grant(READER, BONE_SETTING.grant()), "nothing was new the second time");
	}

	/** The canon layer's input: who read a work, which is a fold rather than a stored flag (§2.5). */
	@Test
	void readershipAnswersWhoHasReadAWork() {
		ReadershipData readership = new ReadershipData();
		WrittenContent manual = manual(1, BONE_SETTING);
		WrittenContent chronicle = work(2, CHRONICLE, new ContentReference(
				new ReferenceTarget.OfEntity(SITE), ReferenceRole.CHAPTER));

		Reading.read(READER, manual, FORMS, new KnowledgePoolData(), readership, journal());
		Reading.read(OTHER_READER, manual, FORMS, new KnowledgePoolData(), readership, journal());
		Reading.read(READER, chronicle, FORMS, new KnowledgePoolData(), readership, journal());

		assertEquals(2, readership.readerCount(manual.id()));
		assertEquals(Set.of(manual.id(), chronicle.id()), Set.copyOf(readership.readBy(READER)));
		assertEquals(0, readership.readerCount(WorkId.of(REGION, 99)),
				"a work nobody has read has no readers, and that is not a failed lookup");
	}

	/** A granting reference with no payload is the ordinary case, and teaches nothing. */
	@Test
	void aGrantingRoleWithNoPayloadTeachesNothing() {
		KnowledgePoolData pools = new KnowledgePoolData();

		Reading.read(READER, work(1, MANUAL, new ContentReference(
				new ReferenceTarget.OfEntity(SITE), ReferenceRole.SUBJECT)),
				FORMS, pools, new ReadershipData(), journal());

		assertTrue(pools.pool(READER).isEmpty());
	}

	/**
	 * A journal the reading path can write its source into. D2's rules are about what is learned and
	 * what is bookkept, so nothing here asserts on it; that this store is separate from the two the
	 * assertions below read is E1's point, and {@code JournalTest} is where it is made.
	 */
	private static JournalData journal() {
		return new JournalData();
	}

	private static WrittenContent manual(int ordinal, KnowledgeFlag about) {
		return work(ordinal, MANUAL, ContentReference.teaching(ReferenceTarget.of(about),
				ReferenceRole.SUBJECT, about.grant()));
	}

	private static WrittenContent work(int ordinal, Identifier form, ContentReference ref) {
		return new WrittenContent(WorkId.of(REGION, ordinal), Optional.empty(),
				Optional.of(FigureId.of(REGION, ordinal)), form, List.of(ref), SITE, 1102,
				new Judgement(40));
	}

	private static KnowledgeFlag flag(String id) {
		return FLAGS.flag(Identifier.parse(id)).orElseThrow();
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
