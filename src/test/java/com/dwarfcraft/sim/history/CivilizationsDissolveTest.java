package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.Liveness;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.population.CivPopulations;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.worklist.WorkListScope;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * T4.1: §S3.6.1's predicate, and the first civilization this simulation dissolved on its own.
 *
 * <pre>
 * dissolve iff  no roster figure is alive
 *         and   every owned population counts zero
 * </pre>
 *
 * <p>§S3.6.1a built the gate before the thing it guards and said so — every assertion there ran
 * against a civilization given a fall date by hand, and it named the debt: <b>the first real
 * dissolved civilization is owed here</b>. {@link #aCivilizationTheSimulationDissolvedOnItsOwn()} is
 * that civilization: a real founding, a real death record, the shipped annual machine, and a fall
 * nobody wrote.
 *
 * <h2>What is being asserted, beyond the answer being right</h2>
 *
 * <p><b>That nothing was notified.</b> The pass reads a civilization's own stored aggregates — the
 * roster its record names, and the pools it owns — and nothing anywhere maintains a counter, holds a
 * subscription or caches a verdict. {@link #theAnswerIsRecomputedAndNeverRemembered()} asks the same
 * question of a history round-tripped through its codec, which is the strongest available statement
 * that there is no hidden state: a codec carries records, not notifications.
 *
 * <p><b>And that the polarity is safe.</b> Liveness is positive evidence of death, so a scope holding
 * half a world buries nobody ({@link #aScopeThatCannotResolveTheRosterBuriesNobody()}). That is what
 * makes the same predicate correct for a region catching up at year 40 as for global history at 300,
 * which is the transfer §S3.6.1 asks to be preserved rather than optimised away.
 *
 * <h2>One prerequisite is not discharged, and it is named rather than worked around</h2>
 *
 * <p><b>Nothing in the shipped tree kills a founding ruler.</b> He is minted at the world tier
 * (§S3.3.1) and the world tier steps no people — the universal pass runs over a region's own drafts,
 * and he is in none of them. So the death record every test below stands on is written by the test,
 * and until a pass ages the people the world tier holds, a played world's civilizations stand
 * forever because their rosters cannot die rather than because the predicate declines to fire.
 * That is a missing writer, in one named place, and it is the whole of what stands between this and
 * a world that buries its own.
 */
class CivilizationsDissolveTest {
	private static final long SEED = 0x4C10_0001L;
	private static final RegionId REGION = RegionId.of(SEED, 0, 0);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final SiteId SEAT = SiteId.ofWorld(SEED, 0);
	private static final FigureId KING = FigureId.of(REGION, 0);
	private static final FigureId HAMMERER = FigureId.of(REGION, 1);

	private static final Identifier THRONE = Identifier.fromNamespaceAndPath("dwarfcraft", "monarch");

	private static final Name NAME = new Name(
			Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "civilization"),
			List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "iron"),
					Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/** A king and a hammerer, both on the roster of one standing civilization. */
	private static final WorldHistory STANDING = WorldHistory.EMPTY
			.with(Civilization.founded(MOUNTAINHOME, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME, 1))
			.with(Reign.acceded(MOUNTAINHOME, KING, 1))
			.with(Incumbency.seated(MOUNTAINHOME, THRONE, HAMMERER, 1));

	// ---- The predicate ----

	/**
	 * <b>Two conjuncts and nothing else</b>, over every combination of the two. No defeat term, no
	 * timer and no roll is not a claim a single case can make — what makes it one is that the answer
	 * is a function of these two inputs and moves with each of them independently.
	 *
	 * <p>The populated arms are unreachable in this build and are asserted anyway: nothing owns a
	 * population pool yet (§S3.5), so the day something does, the term is already carrying its own
	 * evidence rather than being enabled by whoever wires the pools up.
	 */
	@Test
	void bothConjunctsAreRequiredAndEitherOneAlonePreventsIt() {
		assertFalse(Dissolution.dissolves(MOUNTAINHOME, STANDING, nobodyIsDead(), owns(0)),
			"a civilization with living people on its roster was dissolved");

		assertFalse(Dissolution.dissolves(MOUNTAINHOME, STANDING, nobodyIsDead(), owns(400)),
			"a civilization with living people and a population was dissolved");

		assertFalse(Dissolution.dissolves(MOUNTAINHOME, STANDING, dead(KING, HAMMERER), owns(1)),
			"a civilization that still holds one person in a pool it owns was dissolved; the "
					+ "predicate has a second conjunct and it has to be load-bearing");

		assertTrue(Dissolution.dissolves(MOUNTAINHOME, STANDING, dead(KING, HAMMERER), owns(0)),
			"a civilization whose roster is entirely dead and which owns nobody was not dissolved");
	}

	/** One survivor is enough, and it does not have to be the king. */
	@Test
	void oneLivingRosterFigureKeepsACivilizationStanding() {
		assertFalse(Dissolution.dissolves(MOUNTAINHOME, STANDING, dead(KING), owns(0)),
			"a civilization was dissolved with its hammerer still alive; the roster is everybody the "
					+ "record names, not the ruler");

		assertFalse(Dissolution.dissolves(MOUNTAINHOME, STANDING, dead(HAMMERER), owns(0)),
			"a civilization was dissolved with its king still alive");
	}

	/**
	 * <b>Unknown is alive.</b> A scope that cannot resolve the roster answers that nobody is known to
	 * have died, so it dissolves nothing — the polarity that lets one predicate serve a region holding
	 * a fraction of the world and global history holding all of it (§S3.6.1).
	 */
	@Test
	void aScopeThatCannotResolveTheRosterBuriesNobody() {
		assertFalse(Dissolution.dissolves(MOUNTAINHOME, STANDING, Liveness.unknown(), owns(0)),
			"a scope that has never heard of a civilization's people buried them; a partial view of "
					+ "a world must err towards it standing (§S3.6.2)");

		assertTrue(Dissolution.dissolves(MOUNTAINHOME, STANDING, dead(KING, HAMMERER), owns(0)),
			"and a scope that can see them dissolves, which is what makes the line above a polarity "
					+ "rather than a predicate that never fires");
	}

	/**
	 * A civilization whose record names nobody is one that has run out of people, vacuously. DF reads
	 * it the same way, and nothing shipped can mint one — a founding seats a ruler in the block that
	 * mints the civilization, which is §S3.6.1's own answer to whether a same-year founding and death
	 * is reachable.
	 */
	@Test
	void aCivilizationThatNamesNobodyHasRunOut() {
		WorldHistory nameless = WorldHistory.EMPTY.with(Civilization.founded(MOUNTAINHOME,
				TestRaces.MOUNTAIN, TestRaces.DWARF, NAME, 1));

		assertEquals(List.of(), nameless.rosterOf(MOUNTAINHOME));
		assertTrue(Dissolution.dissolves(MOUNTAINHOME, nameless, Liveness.unknown(), owns(0)),
			"a civilization naming nobody at all was kept; 'no roster figure is alive' is vacuously "
					+ "true of an empty roster and that is the reading");
	}

	/**
	 * <b>Stateless and recomputable</b> (§S3.6.1). The same question, asked of a history that has been
	 * written to disk and read back, and asked twice — a codec carries records and not notifications,
	 * so an answer that survives the round trip cannot have come from anything a pass was told.
	 */
	@Test
	void theAnswerIsRecomputedAndNeverRemembered() {
		WorldHistory decoded = WorldHistory.CODEC
				.encodeStart(JsonOps.INSTANCE, STANDING)
				.flatMap(json -> WorldHistory.CODEC.parse(JsonOps.INSTANCE, json))
				.getOrThrow(error -> new AssertionError("a standing world did not round trip: " + error));

		Liveness gone = dead(KING, HAMMERER);

		assertEquals(STANDING.rosterOf(MOUNTAINHOME), decoded.rosterOf(MOUNTAINHOME),
			"the roster did not survive the save; it is derived from the record, so it has to");

		assertTrue(Dissolution.dissolves(MOUNTAINHOME, decoded, gone, owns(0)),
			"a civilization reloaded from disk answered differently from the one in memory, which "
					+ "means something other than its own record decided");

		assertTrue(Dissolution.dissolves(MOUNTAINHOME, decoded, gone, owns(0)),
			"the second identical question got a different answer; the predicate remembers");
	}

	// ---- Where liveness comes from at the world tier ----

	/**
	 * The world tier steps no people, so its answer comes out of the always-resident ledger — by id,
	 * without loading the region the king lived in (§S2.3, §S6.2). Both record shapes count:
	 * <b>a stripped record is still a death</b>, and a caller reaching past {@link
	 * com.dwarfcraft.sim.figure.FigureView} to the full record would report the world's oldest dead as
	 * alive.
	 */
	@Test
	void theWorldTierReadsItsDeadOutOfTheLedgerAndOutOfItsTombstones() {
		FigureLedgerData records = new FigureLedgerData();
		TombstoneLedgerData stubs = new TombstoneLedgerData();

		// A settlement for the two of them to have been withdrawn from. The founding door pays for
		// its figures as of F2.9 (§S3.4), so a ledger wired to storage that refuses every debit is
		// no longer a ledger this door can be exercised against.
		PopulationPoolData pools = new PopulationPoolData();
		pools.establish(SEAT, TestRaces.DWARF, 2);

		FigureLedger ledger =
				new FigureLedger(records, stubs, new PooledRegionStorage(pools));

		FigureDraft living = draft(KING);
		FigureDraft died = draft(HAMMERER).died(140, DeathCauses.OLD_AGE);

		ledger.mint(CivFounded.of(living, SEAT));
		ledger.mint(CivFounded.of(died, SEAT));

		Liveness liveness = Liveness.of(ledger);

		assertFalse(liveness.isDead(KING), "a living record read as dead");
		assertTrue(liveness.isDead(HAMMERER), "a record carrying a death year read as alive");

		ledger.strip(HAMMERER, Optional.of(new Tombstone.DeathPlace(
				Identifier.withDefaultNamespace("overworld"), new BlockPos(0, 64, 0))));

		assertTrue(liveness.isDead(HAMMERER),
			"a stripped record read as alive; a tombstone keeps the death year and is exactly the "
					+ "case the ledger exists to answer without a region load (§S8.3)");

		assertFalse(liveness.isDead(FigureId.of(REGION, 99)),
			"a figure the world has never heard of read as dead");
	}

	// ---- The first real dissolution ----

	/**
	 * <b>The debt §S3.6.1a left open, discharged.</b> A world founded by the real founding path, its
	 * king dead in the ledger, and the shipped annual machine run over it year by year — no hand-set
	 * fall date, no fixture span, and nothing anywhere told the civilization its king had died.
	 *
	 * <p>The death is recorded partway through the run rather than before it, which is the whole
	 * shape of the claim: the civilization stands in every year before it and falls in the year the
	 * pass could first see it, with the fall dated to the year after — the last year it stood is the
	 * year it was still on the list.
	 *
	 * <p>The king dies here because nothing in the shipped tree can kill him (see this class's note),
	 * and that is the one prerequisite this test supplies rather than exercises.
	 */
	@Test
	void aCivilizationTheSimulationDissolvedOnItsOwn() {
		List<CivFounder.Founding> founded = found();
		Chronicle chronicle = commit(founded);
		CivFounder.Founding first = founded.getFirst();
		CivId civ = first.civilization().id();

		int deathYear = 40;
		Obituary obituary = new Obituary();
		WorkListScope scope = PreHistory.worldScope(chronicle, ActorRoster.EMPTY, obituary);

		StageMachine machine = AnnualCycle.machine();

		try (RandomScope world = RandomScope.root(SEED, "global")) {
			for (int year = CivFounding.FOUNDING_YEAR; year <= 60; year++) {
				if (year == deathYear) {
					// What the universal pass would have written, had anything stepped him.
					obituary.buried.add(first.ruler().id());
				}

				PreHistory.runYear(machine, scope, year, world);

				boolean stood = chronicle.state().stoodIn(civ, year);

				assertEquals(year <= deathYear, stood, "in year " + year + " the civilization "
						+ (stood ? "still stood" : "had fallen") + ", which is not what a king who "
						+ "died in " + deathYear + " leaves behind");
			}
		}

		Civilization fallen = chronicle.state().civilization(civ).orElseThrow();

		assertEquals(deathYear + 1, fallen.span().until().orElseThrow(
				() -> new AssertionError(civ.display() + " never fell, and its king died in "
						+ deathYear + "; nothing in the shipped cycle asked")),
			"the fall is dated to the wrong year; a span ends exclusively, so a civilization that "
					+ "stood through the year its last member died falls in the year after");

		assertFalse(chronicle.state().civilizationsIn(deathYear + 1).contains(fallen),
			"a fallen civilization is still on the year's list, so every pass below it steps it");

		assertTrue(chronicle.state().civilization(civ).isPresent(),
			"the record was dropped rather than tombstoned; an id must resolve across dissolution "
					+ "(§S3.6.3)");
	}

	/**
	 * The fall closes what the civilization was holding open, in the same year it is dated to.
	 *
	 * <p>Not decoration: a tenure that outlives its civilization is state the liveness gate silently
	 * stops reporting (§S3.6.1a), and the validator refuses a year that ends holding one. So this is
	 * asserted on the record <em>and</em> by the fact that the run above closed sixty years through
	 * {@link com.dwarfcraft.sim.stage.ValidateStage} without complaint.
	 */
	@Test
	void theFallClosesTheReignAndTheOfficeItWasHolding() {
		List<CivFounder.Founding> founded = found();
		Chronicle chronicle = commit(founded);
		CivFounder.Founding first = founded.getFirst();
		CivId civ = first.civilization().id();

		runUntilFallen(chronicle, first.ruler().id(), 5);

		int fall = chronicle.state().civilization(civ).orElseThrow().span().until().orElseThrow();

		Reign reign = chronicle.state().lineOf(civ).getFirst();
		assertEquals(fall, reign.span().until().orElseThrow(
				() -> new AssertionError("the reign of " + reign.ruler().display() + " outlived the "
						+ "civilization it ruled; the gate would silently stop reporting it")));

		List<Incumbency> offices = new ArrayList<>();

		for (Incumbency incumbency : chronicle.state().incumbencies()) {
			if (incumbency.civ().equals(civ)) {
				offices.add(incumbency);
			}
		}

		assertEquals(1, offices.size(), "the founding office is missing from the record");
		assertEquals(fall, offices.getFirst().span().until().orElseThrow(
				() -> new AssertionError("a tenure outlived the civilization that declared it")));
	}

	/**
	 * <b>Dead is a one-way latch</b> (§S3.6.2): the years after a fall pass over it and change
	 * nothing. A second fall would be two accounts of when one world ended, and {@link Span#ending}
	 * throws on it — so a pass that re-dissolved would take the whole world down with it, which is
	 * what makes this the cheap version of the assertion and the loud one at the same time.
	 */
	@Test
	void aCivilizationFallsOnceAndTheYearsAfterItAreQuiet() {
		List<CivFounder.Founding> founded = found();
		Chronicle chronicle = commit(founded);
		CivId civ = founded.getFirst().civilization().id();

		Obituary obituary = runUntilFallen(chronicle, founded.getFirst().ruler().id(), 5);
		WorldHistory atFall = chronicle.state();

		WorkListScope scope = PreHistory.worldScope(chronicle, ActorRoster.EMPTY, obituary);

		assertDoesNotThrow(() -> {
			try (RandomScope world = RandomScope.root(SEED, "global")) {
				for (int year = 6; year <= 40; year++) {
					PreHistory.runYear(AnnualCycle.machine(), scope, year, world);
				}
			}
		}, "a civilization was dissolved twice; the fall is a latch and setting it again is a "
				+ "contradiction the span refuses");

		assertEquals(atFall.civilization(civ), chronicle.state().civilization(civ),
			"a fallen civilization's record changed in the years after it fell");
	}

	/**
	 * <b>A pass that holds no world ends none.</b> A region's scope declares no chronicle, so its civ
	 * list is empty and the stage iterates nothing — which is why dissolution needs no scope test of
	 * its own, and why a worker on another thread cannot decide a world-scale fact.
	 */
	@Test
	void aScopeWithNoWorldHistoryDissolvesNothing() {
		WorkListScope regionLike = new WorkListScope() {
			@Override
			public String name() {
				return "region:0,0";
			}
		};

		assertDoesNotThrow(() -> {
			try (RandomScope world = RandomScope.root(SEED, "region")) {
				for (int year = 1; year <= 20; year++) {
					PreHistory.runYear(AnnualCycle.machine(), regionLike, year, world);
				}
			}
		}, "a scope with no history reached the chronicle; Chronicle.none() refuses writes rather "
				+ "than dropping them, so this is a write that was attempted");
	}

	// ---- The roster ----

	/**
	 * <b>The roster the predicate reads is the civilization's membership, today.</b> The record names
	 * its rulers and its office-holders; membership is the figures whose {@code primaryEntity} names
	 * the civilization. Those are the same set right now, and this asserts it against a real founding
	 * rather than restating the rule.
	 *
	 * <p>It is expected to fail on the commit that first enrols a member without seating them, and
	 * that is what it is for: the roster is derived from the always-resident history because a sweep
	 * of every figure in the world is the shape §A7 rules out, and the day the two sets diverge that
	 * decision has to be taken again rather than discovered later as civilizations that will not die.
	 */
	@Test
	void theRosterIsTheCivilizationsMembership() {
		List<CivFounder.Founding> founded = found();
		WorldHistory history = commit(founded).state();

		for (CivFounder.Founding founding : founded) {
			CivId civ = founding.civilization().id();
			Set<FigureId> members = new LinkedHashSet<>();

			for (CivFounder.Founding other : founded) {
				if (other.ruler().primaryEntity().filter(civ::equals).isPresent()) {
					members.add(other.ruler().id());
				}
			}

			assertEquals(members, Set.copyOf(history.rosterOf(civ)),
				"the roster of " + civ.display() + " and the figures that belong to it are two "
						+ "different sets; the predicate reads the first and means the second");

			assertFalse(members.isEmpty(), "a founded civilization belongs to nobody, so the line "
					+ "above compares two empty sets and asserts nothing");
		}
	}

	/**
	 * <b>The roster keeps its dead, and it is ordered by the record rather than by write order.</b> A
	 * king whose reign ended is still somebody this civilization named, so a successor's civilization
	 * is not one that has run out of people the moment the old king is buried — and equally, a first
	 * king who outlives his own reign keeps it standing. That is why {@code rosterOf} takes no year.
	 */
	@Test
	void theRosterKeepsItsDeadAndIsOrderedByTheRecord() {
		FigureId successor = FigureId.of(REGION, 2);

		WorldHistory succeeded = WorldHistory.EMPTY
				.with(Civilization.founded(MOUNTAINHOME, TestRaces.MOUNTAIN, TestRaces.DWARF, NAME, 1))
				.with(Reign.acceded(MOUNTAINHOME, successor, 20))
				.with(Reign.acceded(MOUNTAINHOME, KING, 1).ended(20))
				.with(Incumbency.seated(MOUNTAINHOME, THRONE, HAMMERER, 1));

		assertEquals(List.of(KING, successor, HAMMERER), succeeded.rosterOf(MOUNTAINHOME),
			"the roster is not the rulers in accession order followed by the office-holders; it has "
					+ "to be a function of the record and not of the order the record was built in");

		assertFalse(Dissolution.dissolves(MOUNTAINHOME, succeeded, dead(KING, HAMMERER), owns(0)),
			"a civilization was dissolved with its second king alive, because a roster read by year "
					+ "would have dropped him");
	}

	// ---- fixtures ----

	/** A liveness backed by a set somebody adds to, which is what a death record does to the ledger. */
	private static final class Obituary implements Liveness {
		private final Set<FigureId> buried = new HashSet<>();

		@Override
		public boolean isDead(FigureId figure) {
			return buried.contains(figure);
		}
	}

	/** Runs the shipped machine until the year after {@code ruler} dies, and returns what buried him. */
	private static Obituary runUntilFallen(Chronicle chronicle, FigureId ruler, int deathYear) {
		Obituary obituary = new Obituary();
		WorkListScope scope = PreHistory.worldScope(chronicle, ActorRoster.EMPTY, obituary);

		try (RandomScope world = RandomScope.root(SEED, "global")) {
			for (int year = CivFounding.FOUNDING_YEAR; year <= deathYear; year++) {
				if (year == deathYear) {
					obituary.buried.add(ruler);
				}

				PreHistory.runYear(AnnualCycle.machine(), scope, year, world);
			}
		}

		return obituary;
	}

	/** The real founding path, minus the two stores that need a server. */
	private static List<CivFounder.Founding> found() {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			List<CivFounder.Founding> founded = CivFounding.place(SEED, 0, CivilizationCount.CAP,
					TABLES, TEMPLATES, ShippedRegistries.values(), extent(4), RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream).placement().founded();

			assertFalse(founded.isEmpty(), "the founding seated nobody, so there is nothing to bury");
			return founded;
		}
	}

	/** What {@link CivFounding#commit} writes into world history: the civilization, its reign, its office. */
	private static Chronicle commit(List<CivFounder.Founding> founded) {
		Chronicle chronicle = Chronicle.inMemory(WorldHistory.EMPTY);

		for (CivFounder.Founding founding : founded) {
			chronicle.record(founding.civilization());
			chronicle.record(founding.reign());
			chronicle.record(founding.office());
		}

		return chronicle;
	}

	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}

	private static FigureDraft draft(FigureId id) {
		return FigureDraft.living(id, NAME, TestRaces.DWARF, 1, ActorDrafts.UNEXPLAINED,
				Optional.empty(), Genome.EMPTY).withPrimaryEntity(MOUNTAINHOME);
	}

	private static Liveness nobodyIsDead() {
		return Liveness.unknown();
	}

	private static Liveness dead(FigureId... figures) {
		Set<FigureId> buried = Set.of(figures);
		return buried::contains;
	}

	private static CivPopulations owns(int headcount) {
		return civ -> headcount;
	}
}
