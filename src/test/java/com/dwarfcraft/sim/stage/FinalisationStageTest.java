package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.marriage.Betrothals;
import com.dwarfcraft.sim.marriage.MarriageBook;
import com.dwarfcraft.sim.marriage.MarriageGate;
import com.dwarfcraft.sim.marriage.PendingMarriage;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * The finalisation step, run through the shipped machine (§3.1, C4).
 *
 * <p><b>The re-validation is the design, not a safety check.</b> The claims below are all one claim
 * seen from different sides: every condition the proposal asked is asked again in the year the match
 * comes due, and a year is long enough for any of them to have stopped being true. A candidate who
 * died, moved or married in between produces no link — and no error, because none of those three is
 * a defect. They are the reason DF let a year pass instead of reserving the pairing.
 *
 * <p>Rows are scheduled directly rather than waited for, because what is under test is the drain and
 * not the odds. Everything still runs through {@link AnnualCycle#machine()}, so {@link ValidateStage}
 * sees every link this stage writes — which is how "the marriage exemption in §A8.4 is gone and the
 * finalisation stays inside its scope anyway" is asserted without a test that says so.
 */
class FinalisationStageTest {
	private static final long SEED = 0x0BE7_0BAD_5EEDL;

	private static final RegionPos HOME = new RegionPos(3, -2);
	private static final RegionId REGION = HOME.id(SEED);

	private static final Identifier DWARF = TestRaces.DWARF;
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final List<SiteId> SITES = List.of(SiteId.of(REGION, 0), SiteId.of(REGION, 1));

	private static final int BORN = -30;
	private static final int VILLAGERS = 16;

	/** Somebody no scope in this file contains: the row that is not the draining scope's to honour. */
	private static final FigureId STRANGER = FigureId.of(REGION, 5000);

	private static final int PROPOSED = 40;
	private static final int DUE = 41;

	private static final Races PEOPLES = Races.of(java.util.Map.of(DWARF, TestRaces.DWARVES));

	/**
	 * <b>The happy path, and the shape of every failure below.</b> A match promised in year 40 and
	 * left alone becomes a spouse link in year 41, dated to 41 and not to 40 — the marriage happened
	 * in the year it was honoured — and the row is gone from the queue, because a promise is spent by
	 * the pass it was owed to.
	 */
	@Test
	void aMatchNothingDisturbedBecomesAMarriageInTheYearItWasDue() {
		World world = new World();
		Pair pair = world.aPairTheGateAllows();
		world.promise(pair);

		world.runYear(DUE);

		assertTrue(world.married(pair), "a match nobody disturbed did not become a marriage");
		assertEquals(DUE, world.marriedIn(pair),
			"the marriage is dated to the year it was promised rather than the year it was honoured");
		assertFalse(world.queued(pair),
			"the queue still holds a promise the finalisation has spent");
	}

	/** Not honoured early: the gap is a whole year of the cycle, and that is what it is for. */
	@Test
	void nothingIsHonouredBeforeItIsDue() {
		World world = new World();
		Pair pair = world.aPairTheGateAllows();
		world.promise(pair);

		world.runYear(PROPOSED);

		assertFalse(world.married(pair), "a match was honoured in the year it was made");
		assertTrue(world.queued(pair), "a promise not yet due was drained anyway");
	}

	/**
	 * <b>Died.</b> The proposal drew from the living; so does the finalisation, and a pair one of whom
	 * is dead produces no link and no error — a death between the two phases is the world moving on,
	 * not a scheduler defect.
	 */
	@Test
	void aCandidateWhoDiedProducesNoLink() {
		World world = new World();
		Pair pair = world.aPairTheGateAllows();
		world.promise(pair);
		world.people.recordDeath(pair.one(), PROPOSED, DeathCauses.OLD_AGE);

		world.runYear(DUE);

		assertFalse(world.married(pair), "a dead figure was married");
		assertFalse(world.queued(pair), "the promise of a dead pair was kept in the queue");
	}

	/** Both of them dead. The row is dropped by the re-validation, which is where it belongs. */
	@Test
	void aMatchWhoseFiguresAreBothDeadIsDroppedByTheRevalidation() {
		World world = new World();
		Pair pair = world.aPairTheGateAllows();
		world.promise(pair);
		world.people.recordDeath(pair.one(), PROPOSED, DeathCauses.OLD_AGE);
		world.people.recordDeath(pair.other(), PROPOSED, DeathCauses.OLD_AGE);

		world.runYear(DUE);

		assertFalse(world.married(pair), "two dead figures were married to each other");
		assertFalse(world.queued(pair), "a row nobody in it is alive for is still queued");
	}

	/**
	 * <b>Moved.</b> The proposal drew both candidates out of one site's slice (§3.1a), so co-location
	 * is a condition it checked — and the finalisation checks it again, because §4.2 gates births on
	 * the couple living together and a cross-site marriage would be a barren one.
	 */
	@Test
	void aCandidateWhoMovedToAnotherSettlementProducesNoLink() {
		World world = new World();
		Pair pair = world.aPairTheGateAllows();
		world.promise(pair);
		world.moveTo(pair.one(), world.elsewhere(world.homeOf(pair.one())));

		world.runYear(DUE);

		assertFalse(world.married(pair), "a pair living in two settlements was married (§3.1a, §4.2)");
	}

	/** Moved out of every settlement this pass can see, which is the same answer for the same reason. */
	@Test
	void aCandidateWhoLivesNowhereProducesNoLink() {
		World world = new World();
		Pair pair = world.aPairTheGateAllows();
		world.promise(pair);
		world.moveTo(pair.one(), null);

		world.runYear(DUE);

		assertFalse(world.married(pair), "somebody who lives nowhere was married");
	}

	/**
	 * <b>Married somebody else.</b> The proposal filtered its pool on the spouse link and the
	 * finalisation re-tests it, so both phases carry the check and neither inherits it from the gate
	 * (§3.2).
	 */
	@Test
	void aCandidateWhoMarriedSomebodyElseProducesNoLink() {
		World world = new World();
		Pair pair = world.aPairTheGateAllows();
		world.promise(pair);
		world.bonds.relate(pair.one(), LinkKind.SPOUSE, world.someoneElse(pair), PROPOSED);

		world.runYear(DUE);

		assertFalse(world.married(pair), "a married figure was married again");
	}

	/**
	 * <b>A pending match reserves nobody</b> (§3.1). Two promises naming one person, both due in one
	 * year, and one of them loses at re-validation — the case the two-phase shape exists for. The
	 * loser sees a link the {@code single} list was built before, so a drain that trusted the list
	 * alone would write a second spouse for the same person in the same pass.
	 */
	@Test
	void twoPromisesNamingOnePersonProduceOneMarriage() {
		World world = new World();
		Pair first = world.aPairTheGateAllows();
		Pair second = world.anotherPairFor(first.one(), first);
		world.promise(first);
		world.promise(second);

		world.runYear(DUE);

		assertEquals(1, world.spousesOf(first.one()).size(),
			"one person came out of a single pass with more than one spouse; a pending match "
					+ "reserves nobody, and the second promise is supposed to lose (§3.1)");
		assertFalse(world.queued(second), "the losing promise was left in the queue");
	}

	/**
	 * <b>The whole gate is re-run, not a remembered verdict</b> (§10.8). Two figures who become
	 * siblings between the promise and the due year are refused — the kin check reads exactly the
	 * links §5.2 writes, so a birth recorded in the gap is enough to stop a marriage the year before
	 * would have allowed.
	 */
	@Test
	void aPairTheGateWouldNowRefuseProducesNoLink() {
		World world = new World();
		Pair pair = world.aPairTheGateAllows();
		world.promise(pair);

		FigureId mother = world.someoneElse(pair);
		world.bonds.relate(pair.one(), LinkKind.MOTHER, mother, PROPOSED);
		world.bonds.relate(pair.other(), LinkKind.MOTHER, mother, PROPOSED);

		world.runYear(DUE);

		assertFalse(world.married(pair),
			"two figures who share a mother were married; the finalisation kept the proposal's "
					+ "verdict instead of re-running the gate (§3.2, §10.8)");
	}

	/**
	 * <b>Select by scope, do not skip by failure.</b> The queue is world state and the drain runs from
	 * a scope. A row this pass cannot see both ends of is not this pass's to honour: it is left where
	 * it is for the scope that can, rather than written as half a web and thrown out by
	 * {@link ValidateStage} (§A1, §A8.4).
	 */
	@Test
	void aRowThisScopeCannotSeeBothEndsOfIsLeftAloneRatherThanThrownOn() {
		World world = new World();
		Pair pair = world.aPairTheGateAllows();
		world.betrothals.schedule(new PendingMarriage(pair.one(), STRANGER, PROPOSED, DUE));

		world.runYear(DUE);

		assertTrue(world.queued(new Pair(pair.one(), STRANGER)),
			"a row belonging to another scope was drained by this one");
		assertTrue(world.spousesOf(pair.one()).isEmpty(),
			"a link was written to somebody this pass cannot see (§A1)");
	}

	/**
	 * <b>Due means due in this scope's year, never the world's</b> (§A2). A region that comes back
	 * late runs its owed years in order and meets its backlog in the years those rows came due —
	 * nothing expires, and no row is orphaned by a world clock that ran on without it.
	 */
	@Test
	void aBacklogIsDrainedByTheScopesOwnYearsAndNotTheWorlds() {
		World world = new World();
		Pair early = world.aPairTheGateAllows();
		Pair late = world.anotherPairFor(null, early);

		world.betrothals.schedule(new PendingMarriage(early.one(), early.other(), PROPOSED, DUE));
		world.betrothals.schedule(new PendingMarriage(late.one(), late.other(), DUE, DUE + 1));

		world.runYear(DUE);

		assertTrue(world.married(early), "the row due in the year this pass ran was not honoured");
		assertFalse(world.married(late), "a row due next year was honoured this year");

		world.runYear(DUE + 1);

		assertTrue(world.married(late),
			"a row left over from an earlier year never came due; a scope's backlog is drained by "
					+ "its own clock (§A2)");
		assertFalse(world.queued(early) || world.queued(late),
			"the backlog outlived the years that owed it");
	}

	/**
	 * <b>The queue is a year of matches, not a history of them</b> (§3.1). Before C4 a three-century
	 * founding wrote three centuries of unfinalised promises into an always-loaded store; with the
	 * drain in the cycle what a run ends holding is the last year's own promises, so the depth is
	 * bounded by how many settlements can propose in one year rather than by how long the world ran.
	 */
	@Test
	void theQueueDepthIsBoundedByAYearsProposalsRatherThanByTheYearsRun() {
		World world = new World();

		for (int year = 1; year <= 300; year++) {
			world.runYear(year);
		}

		// Both kinds, because by year 300 every one of these villagers is dead and C5 has retyped
		// every marriage they made: counting live spouse links alone would count nothing, and would
		// read as a drain that never drained.
		long marriages = world.bonds.all().stream()
				.filter(bond -> bond.kind() == LinkKind.SPOUSE
						|| bond.kind() == LinkKind.DECEASED_SPOUSE)
				.count();

		// Otherwise the bound below is satisfied by a run in which nothing ever happened.
		assertTrue(marriages > 0, "three centuries produced no marriage, so the depth is a bound on "
				+ "a queue nothing ever went into");

		assertTrue(world.betrothals.size() <= SITES.size(),
			"a three-century run ended holding " + world.betrothals.size() + " promises; at most one "
					+ "site-year of them can still be owed, and anything more is a backlog the drain "
					+ "is not draining");
	}

	/** A world of one region: two settlements of adults, and nowhere else to marry into. */
	private static final class World {
		private final DraftBook people = new DraftBook();
		private final RelationBook bonds = new RelationBook();
		private final MarriageBook betrothals = new MarriageBook();

		private World() {
			for (int ordinal = 0; ordinal < VILLAGERS; ordinal++) {
				people.add(villager(ordinal, SITES.get(ordinal % SITES.size())));
			}
		}

		private void runYear(int year) {
			try (RandomScope root = RandomScope.root(SEED, "region:3,-2");
					RandomScope yearStream = root.push("year:" + year)) {
				AnnualCycle.machine().runYear(scope(), year, yearStream);
			}
		}

		private void promise(Pair pair) {
			betrothals.schedule(new PendingMarriage(pair.one(), pair.other(), PROPOSED, DUE));
		}

		/** Re-drafts somebody at {@code site}, or nowhere at all when it is null. */
		private void moveTo(FigureId figure, SiteId site) {
			FigureDraft was = people.draft(figure).orElseThrow();
			people.add(FigureDraft.living(figure, was.name(), was.race(), was.birthYear(),
					was.profession(), Optional.ofNullable(site), Genome.EMPTY));
		}

		private SiteId homeOf(FigureId figure) {
			return people.draft(figure).orElseThrow().homeSite().orElseThrow();
		}

		private SiteId elsewhere(SiteId site) {
			for (SiteId other : SITES) {
				if (!other.equals(site)) {
					return other;
				}
			}

			throw new AssertionError("the fixture has only one settlement, so nobody can move");
		}

		private boolean married(Pair pair) {
			return spousesOf(pair.one()).contains(pair.other());
		}

		/**
		 * Whether the queue still holds the row for {@code pair}.
		 *
		 * <p>Asked of the pair and not of the queue's size, because the proposal is in the machine
		 * these years run and schedules promises of its own: "the queue is empty" was a claim about
		 * this fixture's luck at the draw, and C7 changed that luck. What every drain claim below
		 * actually means is that the row it put there was spent, or was not.
		 */
		private boolean queued(Pair pair) {
			return betrothals.all().stream()
					.anyMatch(match -> match.involves(pair.one()) && match.involves(pair.other()));
		}

		private int marriedIn(Pair pair) {
			for (Relationship bond : bonds.of(pair.one())) {
				if (bond.kind() == LinkKind.SPOUSE && bond.involves(pair.other())) {
					return bond.since();
				}
			}

			throw new AssertionError(pair.one().display() + " and " + pair.other().display()
					+ " are not married");
		}

		private List<FigureId> spousesOf(FigureId figure) {
			List<FigureId> spouses = new ArrayList<>();

			for (Relationship bond : bonds.of(figure)) {
				if (bond.kind() == LinkKind.SPOUSE) {
					spouses.add(bond.other(figure));
				}
			}

			return spouses;
		}

		/** Somebody in the fixture who is neither of {@code pair}. */
		private FigureId someoneElse(Pair pair) {
			for (int ordinal = 0; ordinal < VILLAGERS; ordinal++) {
				FigureId figure = FigureId.of(REGION, ordinal);

				if (!pair.involves(figure)) {
					return figure;
				}
			}

			throw new AssertionError("the fixture is two people, so there is nobody else");
		}

		/**
		 * A pair the gate would marry, asked of the gate rather than picked by ordinal: sex and
		 * orientation are derived, so any two villagers may be a pair it refuses, and a fixture that
		 * guessed would be testing who the seed made attracted to whom.
		 */
		private Pair aPairTheGateAllows() {
			return anotherPairFor(null, null);
		}

		/**
		 * A pair the gate allows that involves {@code mustInclude} (any pair, when null) and shares
		 * nobody with {@code apartFrom} unless {@code mustInclude} says otherwise.
		 */
		private Pair anotherPairFor(FigureId mustInclude, Pair apartFrom) {
			List<FigureBook.Life> lives = List.copyOf(people.living());

			for (int i = 0; i < lives.size(); i++) {
				for (int j = i + 1; j < lives.size(); j++) {
					FigureBook.Life one = lives.get(i);
					FigureBook.Life other = lives.get(j);
					Pair pair = new Pair(one.figure(), other.figure());

					if (!one.home().equals(other.home())) {
						continue;
					}

					if (mustInclude != null && !pair.involves(mustInclude)) {
						continue;
					}

					if (apartFrom != null && sharesAnyoneBut(pair, apartFrom, mustInclude)) {
						continue;
					}

					if (MarriageGate.allows(one, other, PEOPLES, new RelationBook(), DUE)) {
						return pair;
					}
				}
			}

			throw new AssertionError("no two of the fixture's villagers may marry at all, so nothing "
					+ "under test is testing the drain");
		}

		private static boolean sharesAnyoneBut(Pair pair, Pair other, FigureId allowed) {
			return (other.involves(pair.one()) && !pair.one().equals(allowed))
					|| (other.involves(pair.other()) && !pair.other().equals(allowed));
		}

		private WorkListScope scope() {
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
					return SITES;
				}

				@Override
				public ActorRoster actors() {
					return ActorRoster.EMPTY;
				}

				@Override
				public FigureBook book() {
					return people;
				}

				@Override
				public Races races() {
					return PEOPLES;
				}

				@Override
				public Relations relations() {
					return bonds;
				}

				@Override
				public Betrothals betrothals() {
					return betrothals;
				}
			};
		}
	}

	/** Two figures under test. Not {@link PendingMarriage.Pair}: that one canonicalises by uuid. */
	private record Pair(FigureId one, FigureId other) {
		private boolean involves(FigureId figure) {
			return one.equals(figure) || other.equals(figure);
		}
	}

	private static FigureDraft villager(int ordinal, SiteId home) {
		return FigureDraft.living(FigureId.of(REGION, ordinal), name(ordinal), DWARF, BORN, MASON,
				Optional.of(home), Genome.EMPTY);
	}

	private static Name name(int ordinal) {
		return new Name(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
				List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft",
						"concept_" + ordinal),
						Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));
	}
}
