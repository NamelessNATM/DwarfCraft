package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.Reign;
import com.dwarfcraft.sim.history.Span;
import com.dwarfcraft.sim.history.War;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WarId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.worklist.WorkListScope;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * §A8.3: the pass asserts its own invariants at stage 10, every year, and hard-fails on state that
 * contradicts itself.
 *
 * <p><b>Done criterion.</b> Corrupting a relationship or a span and running the shipped machine over
 * it fails the pass, and the message names what broke and the year it was detected in — which is the
 * year the pass was running, not the year the corrupt record claims.
 *
 * <p>The corruptions here are all writes a producer or a step could plausibly make: a bond dated
 * from a "current year" global, a reign closed against the wrong civ, a war record kept past its
 * belligerent's fall. None of them are refused at construction, which is why the annual check exists.
 */
class AnnualValidationTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final CivId THE_LOWLANDS = CivId.of(SEED, 1);
	private static final CivId NEVER_FOUNDED = CivId.of(SEED, 9);
	private static final WarId WAR = WarId.of(SEED, 0);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");
	private static final LinkKind FRIEND = ActorStepStage.FRIEND;

	private static final Name NAME = new Name(
			Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
			List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "iron"),
					Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));

	/** A world whose spans agree with each other: the control for everything corrupted below. */
	private static final WorldHistory SOUND = WorldHistory.EMPTY
			.with(Civilization.founded(MOUNTAINHOME, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME, new RegionPos(0, 0), 12))
			.with(Civilization.founded(THE_LOWLANDS, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME, new RegionPos(1, 0), 20).fallen(120))
			.with(new Reign(MOUNTAINHOME, figure(0), Span.of(40, 80)))
			.with(new War(WAR, MOUNTAINHOME, THE_LOWLANDS, Span.of(60, 70)));

	// ---- Relationships ----

	/**
	 * A bond dated later than the pass that is running. This is what a step reading a current-year
	 * global instead of {@link StageContext#year()} writes (§A2), and it is invisible afterwards: the
	 * bond looks exactly like one a later year formed.
	 */
	@Test
	void aBondDatedAfterTheYearRunningFailsThePass() {
		RelationBook bonds = new RelationBook(List.of(
				new Relationship(figure(0), figure(1), FRIEND, 60)));

		IllegalStateException failure = assertThrows(IllegalStateException.class,
			() -> runYear(scope(book(), bonds, SOUND), 40));

		assertNamesTheBreakAndTheYear(failure, 40, "60", figure(0).display(), figure(1).display());
	}

	/** A bond to somebody the region cannot see: half a web, and a dependency on another region. */
	@Test
	void aBondWithSomebodyTheScopeCannotSeeFailsThePass() {
		FigureId elsewhere = FigureId.of(RegionId.of(SEED, 40, 40), 0);

		RelationBook bonds = new RelationBook(List.of(
				new Relationship(figure(0), elsewhere, FRIEND, 30)));

		IllegalStateException failure = assertThrows(IllegalStateException.class,
			() -> runYear(scope(book(), bonds, SOUND), 40));

		assertNamesTheBreakAndTheYear(failure, 40, elsewhere.display(), "region:3,-2");
	}

	/** And a bond formed before one of the two was born, checked against the book's own birth years. */
	@Test
	void aBondFormedBeforeAPartyWasBornFailsThePass() {
		RelationBook bonds = new RelationBook(List.of(
				new Relationship(figure(0), figure(1), FRIEND, 15)));

		IllegalStateException failure = assertThrows(IllegalStateException.class,
			() -> runYear(scope(book(), bonds, SOUND), 40));

		assertNamesTheBreakAndTheYear(failure, 40, figure(1).display(), "20");
	}

	/**
	 * The corruption is not required to be this year's: a bond written in year 22 is caught by
	 * whichever pass runs next, however much later that is. That is what makes the year detected
	 * worth printing separately from the year the record claims — the second says when it broke, the
	 * first says which pass to go looking in.
	 *
	 * <p>The party the scope cannot see is checked rather than the birth year deliberately: liveness
	 * does not enter into it, so this is the invariant that still holds two centuries after everybody
	 * involved is dead.
	 */
	@Test
	void anOldCorruptBondIsCaughtByWhicheverYearRunsNext() {
		FigureId elsewhere = FigureId.of(RegionId.of(SEED, 40, 40), 0);

		RelationBook bonds = new RelationBook(List.of(
				new Relationship(figure(0), elsewhere, FRIEND, 22)));

		for (int year : List.of(23, 300)) {
			IllegalStateException failure = assertThrows(IllegalStateException.class,
				() -> runYear(scope(book(), bonds, SOUND), year));

			assertNamesTheBreakAndTheYear(failure, year, elsewhere.display());
		}
	}

	/**
	 * <b>No kind reaches out of scope, marriage included.</b> The loosening C3 added for the two
	 * marriage kinds is gone: §3.1a draws both candidates from one settlement, so a pass that cannot
	 * see both ends of a marriage is not a cross-site match — it is the same defect every other kind
	 * is refused for.
	 *
	 * <p>Asserted over every kind rather than over the two, deliberately. A test naming only the
	 * marriage kinds would pass in a build where the exemption had been reinstated for something
	 * else, and what makes this a check is that the whole enum answers the same way.
	 */
	@Test
	void noBondReachesOutOfScopeWhateverItsKind() {
		FigureId elsewhere = FigureId.of(RegionId.of(SEED, 40, 40), 0);

		for (LinkKind kind : LinkKind.values()) {
			if (!kind.stored()) {
				continue;
			}

			RelationBook bonds = new RelationBook(List.of(
					new Relationship(figure(0), elsewhere, kind, 30)));

			IllegalStateException failure = assertThrows(IllegalStateException.class,
				() -> runYear(scope(book(), bonds, SOUND), 40),
				kind + " reached out of scope and the pass allowed it");

			assertNamesTheBreakAndTheYear(failure, 40, elsewhere.display(), "region:3,-2");
		}
	}

	/** And a bond naming two figures the pass cannot see at all, which was never allowed either. */
	@Test
	void aBondWithNeitherPartyInScopeFailsThePass() {
		FigureId one = FigureId.of(RegionId.of(SEED, 40, 40), 0);
		FigureId other = FigureId.of(RegionId.of(SEED, 41, 41), 0);

		RelationBook bonds = new RelationBook(List.of(
				new Relationship(one, other, LinkKind.SPOUSE, 30)));

		IllegalStateException failure = assertThrows(IllegalStateException.class,
			() -> runYear(scope(book(), bonds, SOUND), 40));

		assertNamesTheBreakAndTheYear(failure, 40, one.display(), other.display(), "region:3,-2");
	}

	// ---- Spans ----

	/** A reign that runs past the fall of the civilization it ruled: somebody ruling nothing. */
	@Test
	void aReignThatOutlivesItsCivilizationFailsThePass() {
		WorldHistory corrupt = SOUND.with(new Reign(THE_LOWLANDS, figure(2), Span.of(100, 200)));

		IllegalStateException failure = assertThrows(IllegalStateException.class,
			() -> runYear(scope(book(), new RelationBook(), corrupt), 140));

		assertNamesTheBreakAndTheYear(failure, 140, figure(2).display(), THE_LOWLANDS.display(),
			"100..200", "20..120");
	}

	/** A reign that began before its civilization was founded is the same defect, other end. */
	@Test
	void aReignThatPredatesItsCivilizationFailsThePass() {
		WorldHistory corrupt = SOUND.with(new Reign(MOUNTAINHOME, figure(2), Span.of(5, 11)));

		IllegalStateException failure = assertThrows(IllegalStateException.class,
			() -> runYear(scope(book(), new RelationBook(), corrupt), 40));

		assertNamesTheBreakAndTheYear(failure, 40, figure(2).display(), MOUNTAINHOME.display());
	}

	/** A span pointing at a civilization nothing recorded: every later query resolves to nothing. */
	@Test
	void aReignOverACivilizationThatDoesNotExistFailsThePass() {
		WorldHistory corrupt = SOUND.with(Reign.acceded(NEVER_FOUNDED, figure(2), 30));

		IllegalStateException failure = assertThrows(IllegalStateException.class,
			() -> runYear(scope(book(), new RelationBook(), corrupt), 40));

		assertNamesTheBreakAndTheYear(failure, 40, NEVER_FOUNDED.display());
	}

	/** A war one belligerent was in no condition to fight, having fallen thirty years earlier. */
	@Test
	void aWarFoughtByAFallenCivilizationFailsThePass() {
		WorldHistory corrupt = SOUND
				.with(new War(WAR, MOUNTAINHOME, THE_LOWLANDS, Span.of(60, 150)));

		IllegalStateException failure = assertThrows(IllegalStateException.class,
			() -> runYear(scope(book(), new RelationBook(), corrupt), 160));

		assertNamesTheBreakAndTheYear(failure, 160, THE_LOWLANDS.display(), WAR.display(),
			"60..150", "20..120");
	}

	// ---- What validation must not refuse ----

	/**
	 * §A8: global history legitimately runs ahead of a region catching up. A pass at year 40 holding
	 * the world's spans out to year 300 is the normal case, not a corruption — refusing a span dated
	 * later than the year running would fail every catch-up in the world.
	 */
	@Test
	void theWorldsSpansMayRunAheadOfARegionCatchingUp() {
		WorldHistory ahead = SOUND
				.with(Civilization.founded(CivId.of(SEED, 2), TestRaces.MOUNTAIN, TestRaces.DWARF,
						NAME, new RegionPos(2, 0), 250))
				.with(Reign.acceded(CivId.of(SEED, 2), figure(2), 260));

		assertDoesNotThrow(() -> runYear(scope(book(), new RelationBook(), ahead), 40));
	}

	/** The control: three centuries of a sound world, validated every one of them, in silence. */
	@Test
	void aSoundWorldValidatesEveryYearForThreeCenturies() {
		DraftBook people = book();
		RelationBook bonds = new RelationBook();
		WorkListScope scope = scope(people, bonds, SOUND);

		assertDoesNotThrow(() -> {
			for (int year = 21; year <= 320; year++) {
				runYear(scope, year);
			}
		});

		assertTrue(bonds.size() > 0, "nothing was written in three centuries; the control proves "
				+ "only that validating an empty book is quiet");
	}

	private static void assertNamesTheBreakAndTheYear(IllegalStateException failure, int year,
			String... named) {
		String message = failure.getMessage();

		assertTrue(message.contains("year " + year),
			"the failure does not say which year it was detected in: " + message);

		for (String name : named) {
			assertTrue(message.contains(name),
				"the failure does not name " + name + ": " + message);
		}
	}

	private static void runYear(WorkListScope scope, int year) {
		try (RandomScope root = RandomScope.root(SEED, scope.name());
				RandomScope yearStream = root.push("year:" + year)) {
			AnnualCycle.machine().runYear(scope, year, yearStream);
		}
	}

	/** Four dwarves born in year 20, three of them actors so the step stage has somebody to run. */
	private static DraftBook book() {
		DraftBook people = new DraftBook();

		for (int ordinal = 0; ordinal < 4; ordinal++) {
			people.add(FigureDraft.living(figure(ordinal), NAME, DWARF, 20, MASON,
				Optional.empty(), Genome.EMPTY));
		}

		return people;
	}

	private static WorkListScope scope(DraftBook people, Relations bonds, WorldHistory history) {
		ActorRoster roster = ActorRoster.EMPTY
				.with(figure(0), ActorCategories.CIV_ACTOR, 20)
				.with(figure(1), ActorCategories.CIV_ACTOR, 20)
				.with(figure(2), ActorCategories.CIV_ACTOR, 20);

		return new WorkListScope() {
			@Override
			public String name() {
				return "region:3,-2";
			}

			@Override
			public Collection<FigureId> figures() {
				return people.figures();
			}

			@Override
			public Collection<SiteId> sites() {
				return List.of();
			}

			@Override
			public ActorRoster actors() {
				return roster;
			}

			@Override
			public FigureBook book() {
				return people;
			}

			@Override
			public Races races() {
				return TestRaces.PEOPLES;
			}

			@Override
			public Relations relations() {
				return bonds;
			}

			@Override
			public Chronicle history() {
				return Chronicle.inMemory(history);
			}
		};
	}

	private static FigureId figure(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}
}
