package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.AnnualPass;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScope;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.RegionSites;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * §2.4's editions, as a query and as a build failure (D10).
 *
 * <p><b>An edition is the same author, the same subject, a later year.</b> All three are on the
 * record already, so the relation is folded at ask time and stored nowhere: a revision link would be
 * a second answer to a question the ledger answers, and the first time the two disagreed there would
 * be nothing to decide between them. {@link #noRecordAnywhereLinksAWorkToTheOneItRevises} is the
 * half that fails the build, and it is checked against a field that is not shipped, because a scan
 * matching nothing passes identically on a tree with the defect and one without.
 *
 * <p>The corpus in the functional cases is synthetic and has to be: a subject comes off the author's
 * pool over the event log (§2.4), nothing in this build writes an event, and so a test waiting for a
 * generated world to produce a chain would assert over nothing forever.
 * {@link #aFoundingProducesNoChainsAndThatIsTheCorrectAnswer} asserts that emptiness rather than
 * leaving it to be read as a failure.
 */
class EditionsAreAQueryTest {
	private static final RegionId REGION = RegionId.of(0xD10L, 2, -3);

	private static final FigureId SCHOLAR = FigureId.of(REGION, 1);
	private static final FigureId A_RIVAL = FigureId.of(REGION, 2);
	private static final SiteId MONASTERY = SiteId.of(REGION, 1);

	private static final Identifier CHRONICLE = Identifier.parse("dwarfcraft:chronicle");

	/** Two events and an abstraction: the three shapes a subject arrives in (§2.1). */
	private static final ReferenceTarget THE_WAR =
			ReferenceTarget.of(EventId.of(REGION, 1));
	private static final ReferenceTarget THE_FLOOD =
			ReferenceTarget.of(EventId.of(REGION, 2));
	private static final ReferenceTarget DUTY =
			new ReferenceTarget.OfTopic(Identifier.parse("dwarfcraft:duty"));

	/**
	 * A stored link between a work and the one it replaces, in the shapes it would arrive in. Loose
	 * enough to catch the field under any of the names it has in the wild, and anchored on the pairing
	 * rather than on the word: {@code dataVersion} and a text set's {@code edition} of a line are not
	 * what §2.4 refuses.
	 */
	private static final Pattern A_STORED_EDITION_LINK = Pattern.compile(
			"\\b[a-z_]*(supersede[sd]?|superseded_by|revises|revised_by|reprints)\\b"
					+ "|\\b[a-z_]*(revision|edition|version|predecessor|successor|replaces)_?"
					+ "(of|link|id|ids|work|works|chain|number)\\b"
					+ "|\\b(previous|prior|next|earlier|later|original)_?(work|edition|revision)\\b",
			Pattern.CASE_INSENSITIVE);

	/** Words that would mean a work record had grown one, scanned over every slot it can reach. */
	private static final List<String> LINKS =
			List.of("revision", "revise", "edition", "supersede", "predecessor", "successor",
					"reprint", "replaces");

	@Test
	void anAuthorsWorksAreGroupedBySubjectAndOrderedByYear() {
		// Deliberately out of order in the corpus: a ledger read back off disk is in id order, and a
		// query that leaned on the order it was handed would be right only in the session that wrote it.
		Editions editions = Editions.of(SCHOLAR, List.of(
				work(3, 340, SCHOLAR, THE_WAR),
				work(1, 200, SCHOLAR, THE_WAR),
				work(2, 275, SCHOLAR, THE_WAR)));

		assertEquals(1, editions.chains().size(), "three works about one war are one chain");

		Editions.Chain war = editions.on(THE_WAR).orElseThrow();

		assertEquals(List.of(200, 275, 340),
				war.works().stream().map(WrittenContent::composedYear).toList(),
				"a chain reads oldest first; the diff between consecutive works is the information");
		assertEquals(200, war.first().composedYear());
		assertEquals(340, war.latest().composedYear());
		assertTrue(war.isRevisited());
	}

	/**
	 * <b>The done criterion's other half.</b> Absent is not a shared key: two works about nothing in
	 * particular are two unrelated works, not a revision of one nameless thing.
	 */
	@Test
	void worksWithNoSubjectDoNotGroupTogether() {
		Editions editions = Editions.of(SCHOLAR, List.of(
				subjectless(1, 200, SCHOLAR),
				subjectless(2, 275, SCHOLAR),
				subjectless(3, 340, SCHOLAR)));

		assertTrue(editions.isEmpty(), "three works with no subject were filed together as a chain: "
				+ editions.chains());
	}

	/** And one carrying a subject beside them is still found. */
	@Test
	void aSubjectlessWorkDoesNotHideTheOneThatHasASubject() {
		Editions editions = Editions.of(SCHOLAR, List.of(
				subjectless(1, 200, SCHOLAR),
				work(2, 275, SCHOLAR, DUTY),
				subjectless(3, 340, SCHOLAR)));

		assertEquals(List.of(DUTY), editions.chains().stream()
				.map(Editions.Chain::subject).toList());
		assertFalse(editions.on(DUTY).orElseThrow().isRevisited(),
				"one work about duty is not yet an edition of anything");
	}

	/** Different subjects are different chains, and one work may be in two of them. */
	@Test
	void aWorkWithTwoSubjectsIsInBothChains() {
		WrittenContent both = new WrittenContent(WorkId.of(REGION, 9), Optional.empty(),
				Optional.of(SCHOLAR), CHRONICLE,
				List.of(new ContentReference(THE_WAR, ReferenceRole.SUBJECT),
						new ContentReference(THE_FLOOD, ReferenceRole.SUBJECT)),
				MONASTERY, 300, new Judgement(2));

		Editions editions = Editions.of(SCHOLAR, List.of(both, work(1, 200, SCHOLAR, THE_WAR)));

		assertEquals(2, editions.chains().size());
		assertEquals(2, editions.on(THE_WAR).orElseThrow().works().size(),
				"a work about two things is about both; picking one would invent a primary subject");
		assertEquals(List.of(both), editions.on(THE_FLOOD).orElseThrow().works());
		assertEquals(List.of(THE_WAR), editions.revisited().stream()
				.map(Editions.Chain::subject).toList());
	}

	/** A bibliography is one author's. Everybody else's books are not part of the answer. */
	@Test
	void anotherAuthorsWorkOnTheSameSubjectIsNotAnEditionOfThisOne() {
		Editions editions = Editions.of(SCHOLAR, List.of(
				work(1, 200, SCHOLAR, THE_WAR),
				work(2, 275, A_RIVAL, THE_WAR),
				anonymous(3, 280, THE_WAR)));

		assertEquals(List.of(200),
				editions.on(THE_WAR).orElseThrow().works().stream()
						.map(WrittenContent::composedYear).toList(),
				"a rival's book and an anonymous one about the same war were folded into this "
						+ "author's chain; an edition is the same author, the same subject, a later year");
	}

	/** An author the corpus never names answers empty, like one who wrote nothing. */
	@Test
	void anAuthorWithNothingInTheCorpusAnswersEmpty() {
		assertTrue(Editions.of(A_RIVAL, List.of(work(1, 200, SCHOLAR, THE_WAR))).isEmpty());
		assertTrue(Editions.of(SCHOLAR, List.of()).isEmpty());
	}

	/** The order is the same on either side of a reload, which is the only reason it is sorted. */
	@Test
	void theSameCorpusInADifferentOrderProducesTheSameAnswer() {
		WrittenContent war = work(1, 200, SCHOLAR, THE_WAR);
		WrittenContent flood = work(2, 200, SCHOLAR, THE_FLOOD);
		WrittenContent duty = work(3, 340, SCHOLAR, DUTY);

		assertEquals(Editions.of(SCHOLAR, List.of(war, flood, duty)),
				Editions.of(SCHOLAR, List.of(duty, war, flood)));
	}

	/**
	 * <b>D10's guard.</b> No slot of a work record, at any depth, links it to another work as a
	 * revision of it. The relation is the fold above and is derived from fields that are already
	 * there.
	 */
	@Test
	void noRecordAnywhereLinksAWorkToTheOneItRevises() {
		Deque<Class<?>> queue = new ArrayDeque<>(List.of(WrittenContent.class));
		Set<Class<?>> seen = new HashSet<>(queue);

		while (!queue.isEmpty()) {
			Class<?> type = queue.pop();
			RecordComponent[] parts = type.getRecordComponents();

			for (RecordComponent part : parts == null ? new RecordComponent[0] : parts) {
				String slot = type.getSimpleName() + "." + part.getName();
				String name = part.getName().toLowerCase(Locale.ROOT);

				for (String link : LINKS) {
					assertFalse(name.contains(link), slot + " links a work to another work it "
							+ "replaces; an edition is the same author, the same subject, a later year, "
							+ "and all three are already on this record (§2.4)");
				}

				for (Class<?> reachable : List.of(part.getType())) {
					if (!reachable.getName().startsWith("com.dwarfcraft.")) {
						continue;
					}

					if ((reachable.isRecord() || reachable.isSealed()) && seen.add(reachable)) {
						queue.push(reachable);
					}

					if (reachable.isSealed()) {
						for (Class<?> shape : reachable.getPermittedSubclasses()) {
							if (seen.add(shape)) {
								queue.push(shape);
							}
						}
					}
				}
			}
		}

		assertTrue(seen.contains(Judgement.class), "the walk never left the top record, so it would "
				+ "pass on slots it never inspected: " + seen);
	}

	/**
	 * And the same absence across the whole build, so the field cannot land on a store instead of on
	 * the record. Comments and string literals are stripped first ({@link SourceScan}): the prose in
	 * {@link Editions} explaining that there is no revision link is the opposite of one.
	 */
	@Test
	void nothingInTheBuildStoresAnEditionLink() {
		assertEquals(Set.of(), SourceScan.filesMatching(A_STORED_EDITION_LINK),
				"something stores what work another work replaces (§2.4); Editions.of folds the "
						+ "relation out of the author, the subject and the year, and a stored link "
						+ "would be a second answer that can disagree with the records");
	}

	/** The guard fires on the field it exists to catch, and not on the ones that are allowed. */
	@Test
	void theScanFiresOnAStoredLinkAndNotOnTheThingsThatMayExist() {
		assertTrue(A_STORED_EDITION_LINK.matcher(
				SourceScan.code("private final WorkId supersedes;")).find());
		assertTrue(A_STORED_EDITION_LINK.matcher(
				SourceScan.code("Optional<WorkId> revisionOf;")).find());
		assertTrue(A_STORED_EDITION_LINK.matcher(
				SourceScan.code("Map<WorkId, WorkId> previousEdition;")).find());
		assertTrue(A_STORED_EDITION_LINK.matcher(
				SourceScan.code("int editionNumber;")).find());

		assertFalse(A_STORED_EDITION_LINK.matcher(SourceScan.code("int dataVersion;")).find(),
				"the scan reads a save version as an edition marker; every persisted record has one");
		assertFalse(A_STORED_EDITION_LINK.matcher(
				SourceScan.code("// there is no supersedes field")).find(),
				"the scan fires on prose arguing against the field, which is how a rationale stops "
						+ "getting written down");
	}

	/**
	 * <b>Empty is the right answer today, and this is where that is written down.</b> A subject is
	 * drawn from the author's pool over the event log (§2.4, D9); nothing in this build writes an
	 * event, so every work three centuries of a region produces carries no subject and no author has
	 * a chain. That is the query working, not the query failing — and the day the log gets writers
	 * this test fails, which is exactly when somebody should look at it.
	 */
	@Test
	void aFoundingProducesNoChainsAndThatIsTheCorrectAnswer() {
		List<WrittenContent> works = found();

		assertFalse(works.isEmpty(), "three centuries of a populated region wrote nothing, so there "
				+ "is no corpus to ask about");

		Set<FigureId> authors = new LinkedHashSet<>();
		int subjects = 0;

		for (WrittenContent work : works) {
			work.author().ifPresent(authors::add);
			subjects += work.refs(ReferenceRole.SUBJECT).size();
		}

		assertFalse(authors.isEmpty(), "a founding of " + works.size() + " works named no author");

		assertEquals(0, subjects, "a founding produced " + subjects + " subject references, so the "
				+ "event log has writers and an author can now be about something. The assertion below "
				+ "is what should change: chains are reachable from a generated world (§2.4, D9)");

		for (FigureId author : authors) {
			assertTrue(Editions.of(author, works).isEmpty(), author.display() + " has a chain in a "
					+ "world whose event log is empty; with no subject on any work there is nothing to "
					+ "group by, and a chain here means works with no subject were grouped together");
		}
	}

	/** One region's three centuries, run the way {@code RegionContentTest} runs them. */
	private static List<WrittenContent> found() {
		long worldSeed = 0x5EED_0F_DEC1_5105L;
		int through = 300;

		Skeleton skeleton = SkeletonGenerator.generate(worldSeed, WorldShape.DEFAULT.over(through));
		RegionTables tables = RegionTables.of(ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());
		RegionPos home = new RegionPos(0, 0);

		RegionScratch scratch = new RegionScratch(home, home.id(worldSeed),
				skeleton.isCivilized(home), tables);

		try (RandomScope region = RandomScope.root(
				RegionSeeds.derive(worldSeed, home.x(), home.z()), home.toString())) {
			try (RandomScope sites = region.push("sites")) {
				RegionSites.found(scratch, skeleton, sites.random());
			}

			AnnualPass.standard().run(scratch, region,
					new CatchUpSpan(RegionState.FIRST_YEAR, through));
		}

		RegionScope scope = scratch.scope();
		return scope.works();
	}

	private static WrittenContent work(int ordinal, int year, FigureId author,
			ReferenceTarget subject) {
		return new WrittenContent(WorkId.of(REGION, ordinal), Optional.empty(), Optional.of(author),
				CHRONICLE, List.of(new ContentReference(subject, ReferenceRole.SUBJECT)), MONASTERY,
				year, new Judgement(2));
	}

	/** A work about nothing the world can name: the ordinary case in this build. */
	private static WrittenContent subjectless(int ordinal, int year, FigureId author) {
		return new WrittenContent(WorkId.of(REGION, ordinal), Optional.empty(), Optional.of(author),
				CHRONICLE, List.of(), MONASTERY, year, new Judgement(2));
	}

	private static WrittenContent anonymous(int ordinal, int year, ReferenceTarget subject) {
		return new WrittenContent(WorkId.of(REGION, ordinal), Optional.empty(), Optional.empty(),
				CHRONICLE, List.of(new ContentReference(subject, ReferenceRole.SUBJECT)), MONASTERY,
				year, new Judgement(2));
	}
}
