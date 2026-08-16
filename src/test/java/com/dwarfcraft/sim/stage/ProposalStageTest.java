package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.marriage.Betrothals;
import com.dwarfcraft.sim.marriage.MarriageBook;
import com.dwarfcraft.sim.marriage.MarriageGate;
import com.dwarfcraft.sim.marriage.PendingMarriage;
import com.dwarfcraft.sim.marriage.SingleListProducer;
import com.dwarfcraft.sim.marriage.Suitor;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntConsumer;

/**
 * The proposal step, run through the shipped machine (§3.1).
 *
 * <p>Everything below goes through {@link AnnualCycle#machine()} rather than calling the stage
 * directly, for the reason {@link CompositionStageTest} does: the claims worth making are about the
 * cycle as assembled — that the pool is a work-list the build phase produced, that the year the
 * matches are stamped with is the pass's, and that a beast is excluded by living nowhere rather than
 * by anything asking what it is.
 */
class ProposalStageTest {
	private static final long SEED = 0x0BE7_0BAD_5EEDL;

	private static final RegionPos HOME = new RegionPos(3, -2);
	private static final RegionId REGION = HOME.id(SEED);

	private static final Identifier DWARF = TestRaces.DWARF;
	private static final Identifier TROLL = Identifier.fromNamespaceAndPath("dwarfcraft", "troll");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	/** Two settlements, so "cross-site" is a thing this fixture can express at all. */
	private static final List<SiteId> SITES = List.of(SiteId.of(REGION, 0), SiteId.of(REGION, 1));

	/** Everybody is an adult of the same people, born the same year: the gate's other four pass. */
	private static final int BORN = -30;

	private static final int VILLAGERS = 16;

	/** The beast, drawn out of the wilds and living nowhere (§A6.5). */
	private static final FigureId MONSTER = FigureId.of(REGION, 900);

	private static final int YEARS = 120;

	/**
	 * <b>The done criterion.</b> Sites make matches, and every one of them is between two residents of
	 * the one settlement that proposed it (§3.1a). Both draws read that site's own pool: DF's
	 * candidate vectors are fields of a site's populace, and a world pool would make nearly every
	 * marriage cross-site and — because §4.2 gates births on the couple living together and nothing
	 * moves a spouse — every one of them barren.
	 */
	@Test
	void everyMatchIsBetweenTwoResidentsOfTheSiteThatProposedIt() {
		World world = new World();
		world.run(YEARS);

		assertFalse(world.matches().isEmpty(),
			"a century of sixteen unmarried adults produced no match at all");

		for (PendingMarriage match : world.matches()) {
			assertFalse(world.crossesSites(match),
				match + " is between two settlements; a draw is reading outside the proposing site "
						+ "(§3.1a), and a cross-site marriage is a barren one (§4.2)");
		}
	}

	/**
	 * <b>The two draws are distinct by construction, not by rejection.</b> The second reads the pool
	 * with the first taken out of it, so a site of exactly two singles produces the only pair it has
	 * — where a re-roll-and-skip scheduler would have wasted the years it drew the same person twice,
	 * and a scheduler with neither would have handed the gate a figure against itself, which throws.
	 */
	@Test
	void aSiteOfTwoStillProducesItsOnlyPair() {
		// Chosen by asking the gate rather than by picking two ordinals and hoping: sex and
		// orientation are derived, so an arbitrary pair may be one the gate refuses, and the claim
		// here is about the draw and not about who the seed made attracted to whom.
		World world = new World(aPairTheGateAllows(), List.of(SITES.get(0)));
		world.run(YEARS);

		assertFalse(world.matches().isEmpty(),
			"a settlement holding exactly two eligible people never matched them");
	}

	/**
	 * <b>Nothing is married in the year it was proposed, and that is the design rather than a gap</b>
	 * (§3.1). The proposal makes a promise; the finalisation is a later pass that re-validates the
	 * pair from scratch, and the gap between them is what makes a year able to go wrong. A stage that
	 * wrote the link would have deleted the gap and the re-validation with it.
	 *
	 * <p>Checked at the end of every year rather than at the end of the run, because after C4 there
	 * is something in the machine that legitimately writes spouse links — so "no link exists" is no
	 * longer the claim. What is still the claim is that no match is a marriage while it is still in
	 * the queue, and the queue a year ends holding is exactly that year's own promises.
	 */
	@Test
	void nothingIsMarriedInTheYearItWasProposed() {
		World world = new World();

		world.runYears(1, YEARS, year -> {
			for (PendingMarriage match : world.betrothals.all()) {
				assertFalse(world.married(match),
					match + " is already a marriage in the year it was promised; the proposal wrote a "
							+ "link, and the finalisation is what honours one");
			}
		});

		assertFalse(world.matches().isEmpty(), "no match was made in the years under test");
	}

	/**
	 * <b>A beast is excluded structurally, by living nowhere.</b> Nothing in the pool's rule, the
	 * stage or the gate names a category — the list is built from the residents of sites, and a
	 * monster was roused out of the wilds against no headcount (§A6.5), so there is no settlement
	 * whose roll it could be on.
	 */
	@Test
	void noBeastIsEverMatchedBecauseNoBeastLivesAnywhere() {
		World world = new World();
		world.run(YEARS);

		for (Suitor single : SingleListProducer.INSTANCE.produce(world.scope(), YEARS)) {
			assertTrue(SITES.contains(single.home()),
				single + " is on the single list out of a place this scope does not have");
		}

		assertTrue(world.people.living().stream().anyMatch(life -> life.figure().equals(MONSTER)),
			"the beast died during the run, so its exclusion was liveness rather than residency");

		for (PendingMarriage match : world.matches()) {
			assertFalse(match.involves(MONSTER), "a beast was matched: " + match);
		}
	}

	/**
	 * <b>The year is a parameter</b> (§A2). Every match is stamped with the year of the pass that
	 * made it and is due in the next one — so a region catching up at year 40 schedules for 41,
	 * whatever the world's clock says elsewhere.
	 */
	@Test
	void everyMatchIsStampedWithThePassesOwnYearAndIsDueTheNext() {
		World world = new World();
		// A window that does not start at year one, and that everybody in the fixture lives through:
		// the point is that the stamp follows the pass rather than a clock, and a run whose people
		// aged out would prove it by producing nothing.
		world.runYears(40, 60);

		assertFalse(world.matches().isEmpty(), "no match was made in the years under test");

		for (PendingMarriage match : world.matches()) {
			assertTrue(match.proposedIn() >= 40 && match.proposedIn() <= 60,
				match + " is dated outside the years this pass ran");
			assertEquals(match.proposedIn() + 1, match.dueIn(),
				match + " is not due in the year after the pass that made it");
		}
	}

	/**
	 * The pool filter, at its source: a spouse takes somebody off the list and a deceased spouse does
	 * not (§3.4). A widow is eligible again, and that is the whole of what keeps a long-lived world
	 * from being nothing but widows.
	 */
	@Test
	void aSpouseLeavesTheSinglePoolAndAWidowReturnsToIt() {
		World world = new World();
		FigureId one = FigureId.of(REGION, 0);
		FigureId other = FigureId.of(REGION, 1);
		FigureId widow = FigureId.of(REGION, 2);
		FigureId buried = FigureId.of(REGION, 3);

		world.bonds.relate(one, LinkKind.SPOUSE, other, 1);
		world.bonds.relate(widow, LinkKind.DECEASED_SPOUSE, buried, 1);

		Set<FigureId> single = new HashSet<>();

		for (Suitor suitor : SingleListProducer.INSTANCE.produce(world.scope(), 2)) {
			single.add(suitor.life().figure());
		}

		assertFalse(single.contains(one), "a married figure is still in the pool");
		assertFalse(single.contains(other), "a married figure is still in the pool");
		assertTrue(single.contains(widow), "a widow was not returned to the pool (§3.4)");
		assertTrue(single.contains(buried), "the other end of a deceased-spouse link was dropped too");
	}

	/**
	 * <b>The stage consumes a named list and reaches no ledger</b> (§A3). It is registered as a
	 * consumer, which is what makes the list get built at all, and its source names no book — a stage
	 * that walked the figures would work identically at one scope and be wrong at the other.
	 */
	@Test
	void theStageStepsAWorkListRatherThanTheFigureLedger() {
		assertEquals(List.of(WorkListKeys.SITE, WorkListKeys.SINGLE), ProposalStage.consumes());

		assertTrue(AnnualCycle.registry().built().contains(WorkListKeys.SINGLE.id()),
			"the single list is not built by the shipped cycle, so the stage would step nothing");

		String code = SourceScan.code(read(Path.of(
				"src/main/java/com/dwarfcraft/sim/stage/ProposalStage.java")));

		for (String forbidden : List.of("book()", "FigureBook", "figures()", "FigureLedger")) {
			assertFalse(code.contains(forbidden),
				"the proposal stage reads " + forbidden + " rather than the list it consumes (§A3)");
		}
	}

	/** A world of one region: two settlements of adults, one monster, and nowhere else to marry into. */
	private static final class World {
		private final DraftBook people = new DraftBook();
		private final RelationBook bonds = new RelationBook();
		private final MarriageBook betrothals = new MarriageBook();

		/**
		 * Every match the proposal ever made, which the queue itself no longer is.
		 *
		 * <p>The finalisation drains what it honours (§3.1), so the store at the end of a century
		 * holds the last year's promises and nothing else. The claims here are about what the
		 * proposal produced across the run, so the run has to keep it — the alternative, asserting
		 * over the leftovers, would be a hundred years of test evidence thrown away by a stage that
		 * is working correctly.
		 */
		private final List<PendingMarriage> proposed = new ArrayList<>();

		private final List<SiteId> sites;

		private World() {
			this(ordinals(VILLAGERS), SITES);
		}

		/** The same fixture with a chosen roster and a chosen set of settlements to spread it over. */
		private World(List<Integer> villagers, List<SiteId> sites) {
			this.sites = sites;

			for (int i = 0; i < villagers.size(); i++) {
				int ordinal = villagers.get(i);
				people.add(FigureDraft.living(FigureId.of(REGION, ordinal), name(ordinal), DWARF, BORN,
						MASON, Optional.of(sites.get(i % sites.size())), Genome.EMPTY));
			}

			// Out of the wilds: no home site, and of a people no villager could marry anyway. Both,
			// so that a run where the pool rule broke still fails on the residency claim rather than
			// being rescued by the gate's race check.
			people.add(FigureDraft.living(MONSTER, name(900), TROLL, BORN, MASON, Optional.empty(), Genome.EMPTY));
		}

		private void run(int years) {
			runYears(1, years);
		}

		private void runYears(int from, int to) {
			runYears(from, to, year -> {
			});
		}

		/** The same run, with {@code afterEachYear} handed the year that has just closed. */
		private void runYears(int from, int to, IntConsumer afterEachYear) {
			StageMachine machine = AnnualCycle.machine();

			try (RandomScope root = RandomScope.root(SEED, "region:3,-2")) {
				for (int year = from; year <= to; year++) {
					try (RandomScope yearStream = root.push("year:" + year)) {
						machine.runYear(scope(), year, yearStream);
					}

					afterEachYear.accept(year);
				}
			}
		}

		private List<PendingMarriage> matches() {
			return List.copyOf(proposed);
		}

		/** Whether the pair of {@code match} hold a live spouse link right now. */
		private boolean married(PendingMarriage match) {
			for (Relationship bond : bonds.of(match.one())) {
				if (bond.kind() == LinkKind.SPOUSE && bond.involves(match.other())) {
					return true;
				}
			}

			return false;
		}

		/** The store the stage writes into, with every write also recorded for the run to read. */
		private Betrothals queue() {
			return new Betrothals() {
				@Override
				public void schedule(PendingMarriage match) {
					if (!betrothals.all().contains(match)) {
						proposed.add(match);
					}

					betrothals.schedule(match);
				}

				@Override
				public List<PendingMarriage> all() {
					return betrothals.all();
				}

				@Override
				public boolean drop(PendingMarriage.Pair pair) {
					return betrothals.drop(pair);
				}
			};
		}

		private boolean crossesSites(PendingMarriage match) {
			return !homeOf(match.one()).equals(homeOf(match.other()));
		}

		private SiteId homeOf(FigureId figure) {
			return people.draft(figure).orElseThrow().homeSite().orElseThrow();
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
					return sites;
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
					return queue();
				}
			};
		}
	}

	/** The shipped dwarves, plus a wild race so the beast is of something (§A6.5). */
	private static final Races PEOPLES = Races.of(Map.of(
			DWARF, TestRaces.DWARVES,
			TROLL, new Race(TROLL, Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
					150, 170, 12, true)));

	/** The first two of the fixture's villagers the gate would marry, as ordinals. */
	private static List<Integer> aPairTheGateAllows() {
		List<FigureBook.Life> lives = List.copyOf(new World().people.living());

		for (int i = 0; i < lives.size(); i++) {
			for (int j = i + 1; j < lives.size(); j++) {
				FigureBook.Life one = lives.get(i);
				FigureBook.Life other = lives.get(j);

				if (one.race().equals(DWARF) && other.race().equals(DWARF)
						&& MarriageGate.allows(one, other, PEOPLES, new RelationBook(), 1)) {
					return List.of(ordinal(one), ordinal(other));
				}
			}
		}

		throw new AssertionError("no two of the fixture's villagers may marry at all, so nothing "
				+ "below is testing the draw");
	}

	private static int ordinal(FigureBook.Life life) {
		for (int i = 0; i < VILLAGERS; i++) {
			if (life.figure().equals(FigureId.of(REGION, i))) {
				return i;
			}
		}

		throw new AssertionError(life.figure() + " is not one of the fixture's villagers");
	}

	private static List<Integer> ordinals(int count) {
		List<Integer> all = new ArrayList<>();

		for (int i = 0; i < count; i++) {
			all.add(i);
		}

		return List.copyOf(all);
	}

	private static Name name(int ordinal) {
		return new Name(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
				List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft",
						"concept_" + ordinal),
						Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
