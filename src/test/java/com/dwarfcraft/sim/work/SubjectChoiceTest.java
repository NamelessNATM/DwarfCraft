package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.event.Event;
import com.dwarfcraft.sim.event.EventLog;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.title.TitleTuple;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * §2.4's narrative engine: what a work is about, and the order in which that is settled.
 *
 * <p>C2's three done criteria are {@link #aScholarWritesAboutAWarFromBeforeHeWasBorn},
 * {@link #anEventNobodyConnectedToTheAuthorWasInIsNeverChosen} and
 * {@link #theSubjectIsSettledBeforeTheTitleIsAskedFor}. The rest hold the shape of what comes out.
 */
class SubjectChoiceTest {
	private static final RegionId REGION = RegionId.of(0xC2L, 5, 2);

	private static final FigureId SCHOLAR = FigureId.of(REGION, 1);
	private static final FigureId A_GENERAL = FigureId.of(REGION, 2);
	private static final FigureId A_STRANGER = FigureId.of(REGION, 3);

	private static final SiteId HOME = SiteId.of(REGION, 0);
	private static final SiteId FAR_SIDE_OF_THE_WORLD = SiteId.of(REGION, 1);

	private static final CivId THE_SCHOLARS_PEOPLE = CivId.of(0xC2L, 0);
	private static final CivId SOMEBODY_ELSES_PEOPLE = CivId.of(0xC2L, 1);

	/**
	 * What the narrative engine is asked for; it does not read the form, and these tests would pass
	 * with any other. The scholarly engine's form-sensitivity is {@code ScholarlyReferencesTest}'s.
	 */
	private static final Identifier A_FORM = FormCandidates.ESSAY;

	private static final Identifier BATTLE = Identifier.fromNamespaceAndPath("dwarfcraft", "battle");
	private static final Identifier RAZING = Identifier.fromNamespaceAndPath("dwarfcraft", "razing");

	/** The scholar was born in 200. Everything below happens before it, on purpose. */
	private static final int BORN = 200;

	/**
	 * <b>Done criterion.</b> A war his people fought two centuries before he was born, and nothing
	 * anywhere had to permit it: the gate is affiliation and not attendance (§2.4), so an event that
	 * touched his civilization is his to write about whether or not he could have been at it.
	 *
	 * <p>This is §2.6's secondhand book falling out of the gate rather than being arranged. What such
	 * an author actually <em>says</em> comes from a knowledge pool holding only what he was told,
	 * which is a different layer and is not what this asserts.
	 */
	@Test
	void aScholarWritesAboutAWarFromBeforeHeWasBorn() {
		Event theWar = new Event(event(0), BATTLE, BORN - 200, 50,
				List.of(THE_SCHOLARS_PEOPLE, A_GENERAL));

		List<ContentReference> about = narrative(List.of(theWar), Optional.empty(),
				Optional.of(THE_SCHOLARS_PEOPLE)).about(SCHOLAR, A_FORM, RandomSource.create(1));

		assertEquals(Optional.of(ReferenceTarget.of(theWar.id())), subjectOf(about),
				"an event that touched the author's own civilization was not selected. It predates "
						+ "his birth, which is the point: a year test here would delete §2.6's "
						+ "secondhand book");
		assertTrue(theWar.year() < BORN, "the fixture stopped being about a war he could not attend");
	}

	/**
	 * <b>Done criterion.</b> A dwarf of one civilization does not write about a siege on the far side
	 * of the world — and importance never rescues one from the gate, which is why the unrelated event
	 * here is the most important thing in the log by a wide margin.
	 */
	@Test
	void anEventNobodyConnectedToTheAuthorWasInIsNeverChosen() {
		Event theSiege = new Event(event(0), RAZING, 300, 1_000,
				List.of(SOMEBODY_ELSES_PEOPLE, A_STRANGER, FAR_SIDE_OF_THE_WORLD));
		Event aSquabbleAtHome = new Event(event(1), BATTLE, 301, 1, List.of(HOME));

		References narrative = narrative(List.of(theSiege, aSquabbleAtHome), Optional.of(HOME),
				Optional.of(THE_SCHOLARS_PEOPLE));

		assertEquals(Optional.of(ReferenceTarget.of(aSquabbleAtHome.id())),
				subjectOf(narrative.about(SCHOLAR, A_FORM, RandomSource.create(1))),
				"the most important event in the world beat the gate. Ranking happens among what "
						+ "affiliation admits and never reaches past it (§2.4)");

		References unaffiliated = narrative(List.of(theSiege), Optional.empty(), Optional.empty());

		assertEquals(List.of(), unaffiliated.about(SCHOLAR, A_FORM, RandomSource.create(1)),
				"an author connected to nothing wrote about something. Empty is the right answer: a "
						+ "work about nothing is what an untitled work is (§2.2)");
	}

	/**
	 * <b>Done criterion.</b> A title is generated from the chosen reference (§2.2), so the subject
	 * has to be settled first. Asserted through the composition path rather than by reading the
	 * source: the title seam is handed what the work is about, and here it sees a subject already
	 * chosen.
	 *
	 * <p>The signature is what actually enforces this — {@link Titles#title} cannot be called without
	 * the references — and this test is what would notice if the argument started arriving empty
	 * because somebody reordered the two statements.
	 */
	@Test
	void theSubjectIsSettledBeforeTheTitleIsAskedFor() {
		Event theWar = new Event(event(0), BATTLE, 180, 50, List.of(THE_SCHOLARS_PEOPLE));
		List<List<ContentReference>> seenByTheTitle = new ArrayList<>();

		long[] ordinals = {0};
		RegionLibrary library = new RegionLibrary(
				() -> Optional.of(WorkId.of(REGION, ordinals[0]++)),
				RegionLibrary.ObjectIds.none(),
				(form, about, year, random) -> {
					seenByTheTitle.add(about);
					return Optional.<TitleTuple>empty();
				},
				Judge.rolled(), Forms.unlearned(),
				narrative(List.of(theWar), Optional.empty(), Optional.of(THE_SCHOLARS_PEOPLE)));

		WrittenContent work = library.compose(SCHOLAR, 0, HOME, 412, RandomSource.create(4))
				.orElseThrow();

		assertEquals(1, seenByTheTitle.size(), "the title seam was not asked exactly once");
		assertEquals(Optional.of(ReferenceTarget.of(theWar.id())),
				subjectOf(seenByTheTitle.getFirst()),
				"the title was generated for a work with no subject yet. §2.2 generates a title from "
						+ "the chosen reference, so a title asked for first is a title of nothing — "
						+ "which is the same defect as a placeholder reference, not a second one");
		assertEquals(seenByTheTitle.getFirst(), work.refs(),
				"the work was recorded as being about something other than what its title was "
						+ "generated from");
	}

	/** {@code refs[0]} carries SUBJECT, and it is first — the shape every consumer reads (§2.1). */
	@Test
	void theSubjectIsTheFirstReference() {
		Event theWar = new Event(event(0), BATTLE, 180, 50,
				List.of(THE_SCHOLARS_PEOPLE, A_GENERAL, HOME));

		List<ContentReference> about = narrative(List.of(theWar), Optional.of(HOME),
				Optional.empty()).about(SCHOLAR, A_FORM, RandomSource.create(1));

		assertEquals(ReferenceRole.SUBJECT, about.getFirst().role());
		assertEquals(ReferenceTarget.of(theWar.id()), about.getFirst().target());
		assertEquals(1, about.stream().filter(ref -> ref.role() == ReferenceRole.SUBJECT).count(),
				"a work claimed two subjects; a biography is a work with a SUBJECT, singular (§2.1)");
	}

	/**
	 * The winner's other objects come with it, and they come in as cast rather than as claims: being
	 * named in a ballad about a battle teaches nobody anything (§2.5).
	 */
	@Test
	void theWinnersOtherObjectsAreHarvestedAsCast() {
		Event theWar = new Event(event(0), BATTLE, 180, 50,
				List.of(THE_SCHOLARS_PEOPLE, A_GENERAL, HOME));

		List<ContentReference> about = narrative(List.of(theWar), Optional.of(HOME),
				Optional.empty()).about(SCHOLAR, A_FORM, RandomSource.create(1));

		assertEquals(List.of(ReferenceTarget.of(THE_SCHOLARS_PEOPLE), ReferenceTarget.of(A_GENERAL),
						ReferenceTarget.of(HOME)),
				about.stream().skip(1).map(ContentReference::target).toList(),
				"the subject's related objects were not harvested in the ledger's own order");

		assertTrue(about.stream().skip(1).allMatch(ref -> ref.role() == ReferenceRole.CHARACTER));
		assertTrue(about.stream().skip(1).noneMatch(ref -> ref.role().grantsKnowledge()),
				"a harvested participant grants knowledge; a work asserts its subject and not its "
						+ "cast (§2.5)");
	}

	/**
	 * <b>Done criterion (D9b).</b> The pick is a uniform draw over pool membership and is not ordered
	 * by importance — asserted with one event that outranks the rest by three orders of magnitude,
	 * which is the fixture the old max-importance scan would have answered with every single time.
	 *
	 * <p>Scoring the pick would have every scholar of a generation writing about the same war.
	 * Importance still decides what a full pool keeps ({@code SubjectPoolTest}); that is the rule this
	 * one is distinguishing itself from rather than contradicting.
	 */
	@Test
	void theSubjectIsDrawnUniformlyAndNotByImportance() {
		Event theGreatWar = new Event(event(0), BATTLE, 180, 10_000, List.of(HOME));
		Event aSquabble = new Event(event(1), BATTLE, 181, 1, List.of(HOME));
		Event aFire = new Event(event(2), RAZING, 182, 2, List.of(HOME));
		Event aFuneral = new Event(event(3), RAZING, 183, 3, List.of(HOME));
		List<Event> pool = List.of(theGreatWar, aSquabble, aFire, aFuneral);

		References narrative = narrative(pool, Optional.of(HOME), Optional.empty());

		int draws = 4_000;
		RandomSource random = RandomSource.create(0xD9B);
		Map<ReferenceTarget, Integer> chosen = new HashMap<>();

		for (int draw = 0; draw < draws; draw++) {
			chosen.merge(subjectOf(narrative.about(SCHOLAR, A_FORM, random)).orElseThrow(), 1,
					Integer::sum);
		}

		int expected = draws / pool.size();

		for (Event event : pool) {
			int count = chosen.getOrDefault(ReferenceTarget.of(event.id()), 0);

			assertTrue(Math.abs(count - expected) < expected / 4,
					() -> "importance " + event.importance() + " was drawn " + count + " times out of "
							+ draws + ", nowhere near the " + expected + " a uniform draw over four pool "
							+ "entries gives. Importance governs retention in the pool, never the pick — "
							+ "ranking here has every scholar of a generation writing about the same war");
		}
	}

	/** Same author, same world, same seed, same subject — the sense in which a draw is reproducible. */
	@Test
	void theSameSeedChoosesTheSameSubject() {
		List<Event> history = List.of(new Event(event(0), BATTLE, 180, 50, List.of(HOME)),
				new Event(event(1), RAZING, 190, 50, List.of(HOME)),
				new Event(event(2), BATTLE, 200, 50, List.of(HOME)));

		References narrative = narrative(history, Optional.of(HOME), Optional.empty());
		References again = narrative(history, Optional.of(HOME), Optional.empty());

		assertEquals(narrative.about(SCHOLAR, A_FORM, RandomSource.create(77)),
				again.about(SCHOLAR, A_FORM, RandomSource.create(77)),
				"the same author in the same world on the same seed chose a different subject");
	}

	/**
	 * A pool entry the log no longer holds is a draw that missed, not an answer. The pool is persisted
	 * and the log is not, so an id can outlive its row; the engine redraws rather than reporting a
	 * work about an event nobody can resolve.
	 */
	@Test
	void aDrawThatResolvesToNothingIsTakenAgain() {
		Event stillOnRecord = new Event(event(0), BATTLE, 180, 50, List.of(HOME));
		Event forgotten = new Event(event(1), RAZING, 190, 9_000, List.of(HOME));

		SubjectPool held = SubjectPool.EMPTY.with(stillOnRecord).with(forgotten);
		References narrative = References.narrative(EventLog.of(List.of(stillOnRecord)),
				affiliation(Optional.of(HOME), Optional.empty()), (author, log, related) -> held);

		assertEquals(Optional.of(ReferenceTarget.of(stillOnRecord.id())),
				subjectOf(narrative.about(SCHOLAR, A_FORM, RandomSource.create(3))),
				"a stale pool entry ended the draw. The one event the log still holds is the only "
						+ "thing this author can be writing about");

		References allStale = References.narrative(EventLog.none(),
				affiliation(Optional.of(HOME), Optional.empty()), (author, log, related) -> held);

		assertEquals(List.of(), allStale.about(SCHOLAR, A_FORM, RandomSource.create(3)),
				"an author whose every pool entry is stale wrote about one of them. Retries are "
						+ "bounded, and giving up is an untitled work rather than a scan of the pool");
	}

	/**
	 * <b>Done criterion (C3c), the other half.</b> The empty answer is a different branch from the one
	 * above — the scan finds nothing rather than finding a winner — and it spends nothing either.
	 *
	 * <p>Load-bearing since D9b, and it was not before: this engine now draws, so the empty path is a
	 * path it could spend a draw on and does not. The rule is that no stage spends randomness where it
	 * can already tell nothing comes out — an empty pool is answerable before the draw, and a
	 * <em>non-empty</em> pool taking one is correct and is what DF does
	 * ({@link #theSubjectIsDrawnUniformlyAndNotByImportance}).
	 */
	@Test
	void anEmptyAnswerSpendsNoRandomness() {
		Event theSiege = new Event(event(0), RAZING, 300, 1_000,
				List.of(SOMEBODY_ELSES_PEOPLE, A_STRANGER, FAR_SIDE_OF_THE_WORLD));

		References unaffiliated = narrative(List.of(theSiege), Optional.empty(), Optional.empty());

		RandomSource handed = RandomSource.create(0xC3C);
		RandomSource untouched = RandomSource.create(0xC3C);

		assertEquals(List.of(), unaffiliated.about(SCHOLAR, A_FORM, handed),
				"an author connected to nothing wrote about something; this asserts the empty path and "
						+ "the fixture no longer reaches it");

		assertEquals(untouched.nextInt(1_000_000), handed.nextInt(1_000_000),
				"the narrative engine consumed a draw on the path where it answers nothing. Every "
						+ "later draw in the composition just shifted, so the world diverges on which "
						+ "engine was asked rather than on what it produced (C3c)");
	}

	/** An author whose id is in the list qualifies personally, with no affiliation on record. */
	@Test
	void theAuthorsOwnIdIsOneOfTheThreeTests() {
		Event hisOwnDuel = new Event(event(0), BATTLE, 240, 3, List.of(SCHOLAR, A_GENERAL));

		assertEquals(Optional.of(ReferenceTarget.of(hisOwnDuel.id())),
				subjectOf(narrative(List.of(hisOwnDuel), Optional.empty(), Optional.empty())
						.about(SCHOLAR, A_FORM, RandomSource.create(1))),
				"an event the author was personally in did not qualify him");
	}

	/** A world that has recorded nothing produces works about nothing, and refuses no author. */
	@Test
	void anEmptyLogIsNotARefusal() {
		References narrative = References.narrative(EventLog.none(),
				References.Affiliation.unknown(), References.Subjects.unsaved());

		assertEquals(List.of(), narrative.about(SCHOLAR, A_FORM, RandomSource.create(1)));

		long[] ordinals = {0};
		RegionLibrary library = new RegionLibrary(
				() -> Optional.of(WorkId.of(REGION, ordinals[0]++)),
				RegionLibrary.ObjectIds.none(), Titles.untitled(), Judge.rolled(), Forms.unlearned(), narrative);

		Optional<WrittenContent> composed =
				library.compose(SCHOLAR, 0, HOME, 412, RandomSource.create(1));

		assertTrue(composed.isPresent(),
				"a scope with no event log refused a composition. Nothing to write about is an "
						+ "untitled work, not a work that never happened — the one refusal is the "
						+ "author with no knowledge record (§2.4)");
		assertEquals(List.of(), composed.orElseThrow().refs());
		assertFalse(composed.orElseThrow().title().isPresent());
	}

	/** An event cannot be a character in its own story, and so cannot end up titled after itself. */
	@Test
	void anEventDoesNotListItself() {
		EventId id = event(0);

		IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
				() -> new Event(id, BATTLE, 180, 50, List.of(id, HOME)));

		assertTrue(refused.getMessage().contains("itself"), refused.getMessage());
	}

	private static References narrative(List<Event> events, Optional<SiteId> site,
			Optional<CivId> civ) {
		return References.narrative(EventLog.of(events), affiliation(site, civ),
				References.Subjects.unsaved());
	}

	private static References.Affiliation affiliation(Optional<SiteId> site, Optional<CivId> civ) {
		return new References.Affiliation() {
			@Override
			public Optional<SiteId> site(FigureId author) {
				return author.equals(SCHOLAR) ? site : Optional.empty();
			}

			@Override
			public Optional<CivId> civ(FigureId author) {
				return author.equals(SCHOLAR) ? civ : Optional.empty();
			}
		};
	}

	private static Optional<ReferenceTarget> subjectOf(List<ContentReference> about) {
		return about.stream()
				.filter(ref -> ref.role() == ReferenceRole.SUBJECT)
				.map(ContentReference::target)
				.findFirst();
	}

	private static EventId event(long ordinal) {
		return EventId.of(REGION, ordinal);
	}

}
