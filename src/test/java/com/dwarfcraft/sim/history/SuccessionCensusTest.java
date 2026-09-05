package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.fail;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.LedgerBook;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.harness.SuccessionCensus;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.office.Candidate;
import com.dwarfcraft.sim.office.CandidateGates;
import com.dwarfcraft.sim.office.Candidates;
import com.dwarfcraft.sim.office.Gate;
import com.dwarfcraft.sim.office.HeirArm;
import com.dwarfcraft.sim.office.HeirGate;
import com.dwarfcraft.sim.office.Lineage;
import com.dwarfcraft.sim.office.Offices;
import com.dwarfcraft.sim.office.Opening;
import com.dwarfcraft.sim.office.Polity;
import com.dwarfcraft.sim.office.Roster;
import com.dwarfcraft.sim.office.RosterTier;
import com.dwarfcraft.sim.office.Seat;
import com.dwarfcraft.sim.office.SeatBookData;
import com.dwarfcraft.sim.office.SeatFill;
import com.dwarfcraft.sim.office.ShippedOffices;
import com.dwarfcraft.sim.office.Succession;
import com.dwarfcraft.sim.office.SuccessionPass;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.site.SiteHoldings;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * V10.1: <b>the succession census</b> (§11) — the shipped world tier's three hundred years over its
 * nine civilizations, every seat it fills written down, and compared whole-run on every build.
 *
 * <p>§11 owes a run of the production path compared entry by entry against a checked-in file of
 * {@code (year, entity, office, seat index, arm taken, incoming figure)} and nothing derived. That
 * file is {@link SuccessionCensus}, this is what takes it, and the comparison is ordered and
 * exhaustive rather than a set or a count — because <b>the thing being caught is the same seats
 * filled by different people</b>. The pass shares one stream per entity per year and §4.1's seat
 * order decides which seat spends the first draw, so getting the sort direction wrong moves every
 * draw in the pass without changing any total. §10 names this census as what catches that, and a
 * census of counts could not.
 *
 * <h2>The three fields beyond §11's six, and why each is a finding on its own</h2>
 *
 * <p><b>The gate that refused, on the heir arm.</b> {@link HeirArm#gather} answers with a list, and
 * an empty one is three worlds at once: the departing holder had no children, their children are
 * all dead, or their children were reached and every one of them failed a gate. Those are not the
 * same finding about the office templates — the first is a fact about births, the last is a fact
 * about membership — and the arm returns the same emptiness for all three. {@link Gate} is what
 * separates them (V5.1 made the refusal a reason rather than a boolean for exactly this).
 *
 * <p><b>The tier 2 pool size at each fill.</b> A mint is what tier 3 does when tier 2 answered with
 * nobody (§7.3), and tier 2 answers with nobody in two unrelated worlds: the roster held nobody the
 * pool builder would look at, or it held people and the filters refused all of them. Both produce a
 * stranger and the identical row otherwise. <b>The draws each fill spent</b> is the third, because
 * §10's parity is the property the shared stream makes fragile and a moved draw shows there first.
 *
 * <h2>How the three are read without changing the world</h2>
 *
 * <p>The world is run by the production cascade — {@link CivSuccession#arms} answering with the real
 * {@code WorldgenFill} — and {@link ObservedFill} sits <em>around</em> it rather than in place of
 * it. Every choice is production's; the observer recomputes only the pure halves of the arms
 * ({@link HeirArm#gather}'s walk with {@link CandidateGates#refusal} in place of its predicate, and
 * {@link RosterTier#pool}) to describe what production just did. Neither touches the stream, so the
 * censused world is the shipped world by construction rather than by restatement — which is what
 * separates this from {@code MarriageCensusTest}'s observed stage, where the draw itself had to be
 * rewritten.
 *
 * <p><b>The labels are self-checking.</b> The observer builds its own candidate, lineage and roster
 * seams — the same three lines {@link CivSuccession} builds privately — and a drifted one would
 * mislabel silently rather than fail. So every row is asserted against production's own answer as it
 * is written: a heir-arm fill must be somebody the observed walk gathered, a tier 2 fill must be
 * somebody the observed pool held, and a mint must have happened against an empty one, because tier
 * 2 fills whenever its pool has anybody in it at all. {@link #theObservedFillRunsTheShippedWorld()}
 * is the other half: the same world with and without the observer has to come out with the same
 * seats, the same people and the same drained settlements.
 *
 * <h2>A red census is a finding, not a fixture to refresh</h2>
 *
 * <p>This test failing means this world's succession changed. That is a legitimate thing for a
 * deliberate mechanic change to do and an illegitimate thing for anything else to do, and the two
 * are told apart by somebody writing down which mechanic moved. <b>Regenerating the census is a
 * changelog line</b>, so the refresh is behind an environment variable and never happens as a side
 * effect of a build:
 *
 * <pre>DWARFCRAFT_SUCCESSION_CENSUS=1 ./gradlew test --tests '*SuccessionCensusTest' --rerun</pre>
 *
 * <p>{@code --rerun} because an environment variable is not a task input: a second census is
 * otherwise reported UP-TO-DATE and the previous run's numbers stay on disk looking current.
 *
 * <p><b>Cheap enough to be a build test</b>, which is the other half of being a baseline: the
 * founding is a dial's worth of civilizations and the three centuries are the world tier's own
 * stages over nine entities, with no region founded under them. The two dials are overridable
 * ({@code DWARFCRAFT_SUCCESSION_CENSUS_SEED}, {@code _YEARS}) for reading a second world, and a run
 * at other dials is refused against the stored ones rather than reported as a world that moved.
 */
class SuccessionCensusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/** Set to {@code 1} to rewrite the census instead of comparing against it. */
	private static final String REGENERATE = "DWARFCRAFT_SUCCESSION_CENSUS";

	/** The seed the other censuses read, so all of them are reading the same world. */
	private static final long WORLD_SEED = seed();

	/** The pre-history dial's default, and the span §11 asks for (§S7.1). */
	private static final int FOUNDED_THROUGH = years();

	private static final WorldShape SHAPE = WorldShape.DEFAULT;

	/**
	 * The span the always-on parity check runs, and it is {@code TheShippedPreHistoryRunsTheCascade}'s
	 * for its reason: long enough for Pass B to materialise, the cascade to fill, and the fills to be
	 * buried and stepped again, and short enough to be run twice beside the census itself.
	 */
	private static final int PARITY_YEARS = 40;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static long seed() {
		String override = System.getenv("DWARFCRAFT_SUCCESSION_CENSUS_SEED");
		return override == null ? 0x5EED_0F_DEC1_5105L : Long.parseLong(override);
	}

	private static int years() {
		String override = System.getenv("DWARFCRAFT_SUCCESSION_CENSUS_YEARS");
		return override == null ? 300 : Integer.parseInt(override);
	}

	/**
	 * The comparison. Every seat this world fills, in order, against the one on disk.
	 *
	 * <p>The dials are checked before the rows, because a run at another seed or another span is not
	 * a world that moved — it is a different world, and reporting its first fill as a divergence
	 * would send somebody looking for a mechanic that did not change.
	 */
	@Test
	void everySeatIsFilledAsTheCensusSaysItWas() throws IOException {
		Run run = run(FOUNDED_THROUGH, true);

		assertFalse(run.civilizations().isEmpty(),
			"the placement founded nothing; the census would be of a world that was never founded");
		assertNotEquals(0, run.seats.size(),
			"no entity has a seat after " + FOUNDED_THROUGH + " years; Pass B never ran, which "
					+ "means the per-civ step never found a succession to step (§4.2)");

		SuccessionCensus taken = run.census();

		if ("1".equals(System.getenv(REGENERATE))) {
			taken.write();
			LOGGER.info("wrote {} — {}", SuccessionCensus.PATH, taken.describe());
			report(taken);
			return;
		}

		SuccessionCensus stored = SuccessionCensus.load();

		if (!stored.dials().equals(taken.dials())) {
			fail("this run founded " + taken.dials() + " and the census was taken over "
					+ stored.dials() + ", so there is nothing here to compare it against. The dials "
					+ "are overridable for reading a second world; the census is of the shipped "
					+ "ones. " + SuccessionCensus.REFRESH);
		}

		compare(stored, taken);
	}

	/**
	 * One run against the stored one, reported as the first thing that moved.
	 *
	 * <p>The rows first and field by field, because that is where a moved draw surfaces and because
	 * a fill that changed in three ways is one event. The totals and the drain after them: they are
	 * what the rows cannot say, so a run whose every fill matches and whose vacancies do not is a
	 * real finding and has to have somewhere to be reported from.
	 */
	private static void compare(SuccessionCensus was, SuccessionCensus is) {
		int censused = Math.min(was.fills().size(), is.fills().size());

		for (int ordinal = 0; ordinal < censused; ordinal++) {
			SuccessionCensus.Fill before = was.fills().get(ordinal);
			SuccessionCensus.Fill after = is.fills().get(ordinal);

			if (!before.equals(after)) {
				fail("fill " + ordinal + " of " + was.fills().size() + " moved: "
						+ after.against(before) + ". The succession of this world changed, which is "
						+ "a finding until somebody writes down which mechanic moved it: the pass "
						+ "shares one stream per entity per year and §4.1's seat order decides who "
						+ "spends the first draw, so a change under any earlier seat moves every "
						+ "later one. " + SuccessionCensus.REFRESH
						+ "\n  census: " + before.describe()
						+ "\n     ran: " + after.describe());
			}
		}

		if (was.fills().size() != is.fills().size()) {
			fail("this run filled " + is.fills().size() + " seats and the census recorded "
					+ was.fills().size() + ", agreeing on the first " + censused + ". "
					+ (is.fills().size() > was.fills().size()
							? "The first one it did not record is " + is.fills().get(censused).describe()
							: "The first one it recorded and this run did not make is "
									+ was.fills().get(censused).describe())
					+ ". " + SuccessionCensus.REFRESH);
		}

		if (!was.totals().equals(is.totals())) {
			fail("every fill matches the census and the run as a whole does not: "
					+ is.totals().against(was.totals()) + ". What moved is something no row carries "
					+ "— a seat offered and left empty writes none (§7.5). "
					+ SuccessionCensus.REFRESH);
		}

		for (Map.Entry<UUID, SuccessionCensus.Drain> site
				: SuccessionCensus.ordered(is.drain()).entrySet()) {
			SuccessionCensus.Drain before = was.drain().get(site.getKey());

			if (before == null) {
				fail("settlement " + site.getKey() + " paid for somebody in this run and the census "
						+ "has no row for it. " + SuccessionCensus.REFRESH);
			}

			if (!before.equals(site.getValue())) {
				fail("settlement " + site.getKey() + " is " + site.getValue().withdrawn() + " of "
						+ site.getValue().established() + " people lighter and the census says "
						+ before.withdrawn() + " of " + before.established() + " (§7.3). "
						+ SuccessionCensus.REFRESH);
			}
		}

		assertEquals(was.drain().size(), is.drain().size(), "the census holds settlements this run "
				+ "never drew from, so part of it is a record of nothing. "
				+ SuccessionCensus.REFRESH);
	}

	/**
	 * The observer is inert: one world run with it and without it is one world.
	 *
	 * <p>What makes the census above worth reading. {@link ObservedFill} spends no randomness and
	 * installs nobody — it recomputes two pure functions and reads the ledger's size — so a drift
	 * here is not a wrong number but a census of a world nobody plays, which is the one failure a
	 * whole-run comparison cannot catch by itself: the stored file would have been written by the
	 * same drifted observer. Comparing the seat book, the ledger and the drained settlements catches
	 * it, because a draw that moved by one seats a different person and the world diverges there.
	 */
	@Test
	void theObservedFillRunsTheShippedWorld() {
		Run shipped = run(PARITY_YEARS, false);
		Run observed = run(PARITY_YEARS, true);

		assertNotEquals(0, shipped.seats.size(),
			"the shipped run materialised no seat; the comparison would hold vacuously");

		assertEquals(shipped.seats.entries(), observed.seats.entries(),
			"the observed run left a different seat book; the census is describing a world that is "
					+ "not the shipped one");
		assertEquals(shipped.ledger.size(), observed.ledger.size(),
			"the observed run named a different number of people");
		assertEquals(shipped.drain(), observed.drain(),
			"the observed run drained the settlements differently");
		assertEquals(shipped.rosters(), observed.rosters(),
			"the observed run left different rosters");

		assertNotEquals(0, observed.tally.fills.size(),
			"the observer recorded no fill over a run that filled seats; the census would be a file "
					+ "of nothing that looks like a world nobody governs");
	}

	// ---- the run ----

	/**
	 * A world founded through the production path and stepped for {@code years} years of world-tier
	 * pre-history — the placement loop with its re-rolls, the shipped machine, and the world scope
	 * {@link WorldFounding#worldScope} builds, with in-memory stores standing in for a server's saved
	 * data.
	 */
	private static Run run(int years, boolean observe) {
		Skeleton skeleton = SkeletonGenerator.generate(WORLD_SEED, SHAPE.over(years));
		CivFounding.Roster placed = place(skeleton);
		FoundingCommit commit = FoundingCommit.of(placed);

		SeatBookData seats = new SeatBookData();
		Relations relations = new RelationBook();
		SiteHoldings holdings = new SiteHoldings(commit.sites(), commit.pools());
		Races races = ShippedRaces.load();
		Offices offices = ShippedOffices.load();

		CivSuccession succession = new CivSuccession(commit.chronicle(), seats,
				ShippedCivTemplates.load(), offices, commit.ledger(), relations, races, holdings,
				commit.pools()::population, TABLES.requireLexicon(), TABLES.requireGrammar());

		Tally tally = new Tally();
		Succession stepped = observe
				? new ObservedSuccession(succession, tally,
						new Observer(commit.chronicle(), commit.ledger(), relations, races, offices))
				: succession;

		WorkListScope scope = PreHistory.worldScope(commit.chronicle(), ActorRoster.EMPTY,
				new LedgerBook(() -> commit.chronicle().state().everyRosterFigure(), commit.ledger()),
				races, stepped);

		StageMachine machine = AnnualCycle.machine();

		try (RandomScope world = RandomScope.root(WORLD_SEED, scope.name())) {
			for (int year = CivFounding.FOUNDING_YEAR; year <= years; year++) {
				PreHistory.runYear(machine, scope, year, world);
			}
		}

		return new Run(placed, commit.chronicle(), commit.ledger(), commit.pools(), holdings, seats,
				tally, years);
	}

	/** The placement, through the reject-and-re-roll loop the shipped founding runs it in (§S3.3). */
	private static CivFounding.Roster place(Skeleton skeleton) {
		int asked = CivilizationCount.defaultFor(SHAPE);

		return FoundingAttempts.found(WORLD_SEED, RejectPolicy.DEFAULT, FoundingAbort.never(),
				FoundingWatch.none(),
				(stream, attempt) -> CivFounding.place(WORLD_SEED, 0, asked, TABLES,
						ShippedCivTemplates.load(), ShippedRegistries.values(), skeleton.extent(),
						RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream),
				FoundingAttempts.Years.none()).world();
	}

	/** What one run leaves behind, and the reads the census is taken off. */
	private record Run(CivFounding.Roster placed, Chronicle chronicle, FigureLedger ledger,
			PopulationPoolData pools, SiteHoldings holdings, SeatBookData seats, Tally tally,
			int years) {
		/** This run as the file records it. */
		SuccessionCensus census() {
			int standing = 0;
			int held = 0;

			for (SeatBookData.Standing entry : seats.entries()) {
				for (Seat seat : entry.seats()) {
					standing++;
					held += seat instanceof Seat.Held ? 1 : 0;
				}
			}

			return new SuccessionCensus(SHAPE.toString(), WORLD_SEED, years, civilizations().size(),
					new SuccessionCensus.Totals(standing, held, tally.offers, tally.vacated,
							tally.draws),
					tally.fills, drain());
		}

		List<CivId> civilizations() {
			List<CivId> civs = new ArrayList<>();

			for (CivFounder.Founding founding : placed.founded()) {
				CivId civ = founding.civilization().id();

				if (!civs.contains(civ)) {
					civs.add(civ);
				}
			}

			return civs;
		}

		/**
		 * What every settlement has paid, and what it had to pay it out of: the pools' own
		 * withdrawal counter against the headcount the founding established (§S3.4). Read rather
		 * than accumulated, so the census's mint rows have something to be checked against — the
		 * counter holds the founding's ten as well as every promotion.
		 */
		Map<UUID, SuccessionCensus.Drain> drain() {
			Map<UUID, SuccessionCensus.Drain> drained = new LinkedHashMap<>();

			for (PopulationPoolData.SitePool pool : pools.pools()) {
				int withdrawn = pools.withdrawn(pool.site());

				if (withdrawn > 0) {
					drained.put(pool.site().uuid(),
							new SuccessionCensus.Drain(withdrawn, pools.base(pool.site())));
				}
			}

			return SuccessionCensus.ordered(drained);
		}

		Map<CivId, Integer> rosters() {
			Map<CivId, Integer> sizes = new LinkedHashMap<>();

			for (CivId civ : civilizations()) {
				sizes.put(civ, chronicle.state().rosterOf(civ).size());
			}

			return sizes;
		}
	}

	// ---- the observer ----

	/**
	 * The production succession, with the arms wrapped and the year's stream counted.
	 *
	 * <p>Every question but {@link #arms} is the delegate's answer verbatim: the polity, the store
	 * and the office table are what the world tier already holds, and a wrapper that rebuilt any of
	 * them would be stepping a different world.
	 */
	private static final class ObservedSuccession implements Succession {
		private final CivSuccession delegate;
		private final Tally tally;
		private final Observer observer;

		private ObservedSuccession(CivSuccession delegate, Tally tally, Observer observer) {
			this.delegate = delegate;
			this.tally = tally;
			this.observer = observer;
		}

		@Override
		public boolean isEmpty() {
			return delegate.isEmpty();
		}

		@Override
		public Optional<Polity> at(EntityId entity, int year) {
			return delegate.at(entity, year);
		}

		@Override
		public void store(Polity polity) {
			delegate.store(polity);
		}

		@Override
		public Offices offices() {
			return delegate.offices();
		}

		@Override
		public SuccessionPass.Figures figures() {
			return delegate.figures();
		}

		@Override
		public SeatFill arms(RandomSource random) {
			Draws draws = new Draws(random, tally);
			return new ObservedFill(delegate.arms(draws), draws, observer, tally);
		}
	}

	/**
	 * The census's own reads of the world, in the three seams {@link CivSuccession} assembles
	 * privately for the arms.
	 *
	 * <p>Rebuilt rather than borrowed because they are private and because nothing here is allowed
	 * to be on the path that decides anything: these answer questions <em>about</em> a fill that has
	 * already happened. A copy that drifted from the original would mislabel rows silently, which is
	 * why every label {@link ObservedFill} writes is checked against production's own answer.
	 */
	private record Observer(Chronicle chronicle, FigureLedger ledger, Relations relations,
			Races races, Offices offices) {
		Candidates candidates() {
			return figure -> ledger.resolve(figure)
					.map(record -> new Candidate(record, chronicle.state().linksOf(figure)));
		}

		Lineage lineage() {
			return figure -> Descent.children(relations, figure);
		}

		Roster roster() {
			return entity -> entity instanceof CivId civ
					? chronicle.state().rosterOf(civ)
					: List.of();
		}

		/**
		 * What the heir arm's walk did, for a seat the drain is about to offer.
		 *
		 * <p>{@link HeirArm#gather} answers with the generation it stopped at and says nothing about
		 * why it stopped, so the walk is re-run here with {@link CandidateGates#refusal} where the
		 * predicate sits — the same seed, the same stamp, the same exit, and no draw either way. The
		 * gathered list is then compared against the real one, because a walk that has drifted is a
		 * column that reports the refusals of a search production did not make.
		 */
		Heir heir(Opening opening, Optional<FigureView> departing) {
			if (departing.isEmpty() || !opening.office().hereditary()) {
				return Heir.notTaken();
			}

			Candidates candidates = candidates();
			Lineage lineage = lineage();
			HeirGate gate = HeirGate.declared(opening, races, offices);

			Set<FigureId> stamped = new LinkedHashSet<>();
			stamped.add(departing.get().id());

			List<FigureId> frontier = List.of(departing.get().id());
			Map<String, Integer> refusals = new LinkedHashMap<>();
			List<FigureId> gathered = List.of();
			int reached = 0;

			while (!frontier.isEmpty()) {
				List<FigureId> admitted = new ArrayList<>();
				List<FigureId> next = new ArrayList<>();

				for (FigureId parent : frontier) {
					for (FigureId child : lineage.childrenOf(parent)) {
						// Before the resolve and before the liveness test, exactly as the walk
						// stamps: a dead child is consumed, and a second path to them finds them
						// spent (§1.6).
						if (!stamped.add(child)) {
							continue;
						}

						reached++;
						Optional<Candidate> resolved = candidates.at(child);

						if (resolved.isEmpty()) {
							bump(refusals, "unresolvable");
							continue;
						}

						if (resolved.get().figure().isDead()) {
							bump(refusals, "dead");
							continue;
						}

						Optional<Gate> refusal =
								CandidateGates.refusal(resolved.get(), opening, races, offices);

						if (refusal.isEmpty()) {
							admitted.add(child);
						} else {
							bump(refusals, refusal.get().toString());
							next.add(child);
						}
					}
				}

				if (!admitted.isEmpty()) {
					gathered = List.copyOf(admitted);
					break;
				}

				frontier = next;
			}

			List<FigureId> production =
					HeirArm.gather(departing.get().id(), candidates, lineage, gate);

			if (!gathered.equals(production)) {
				throw new IllegalStateException("the census's heir walk gathered " + gathered
						+ " where HeirArm gathered " + production + " for " + opening
						+ "; the refusal column would describe a search production did not make");
			}

			return new Heir(true, gathered, reached, refusals);
		}
	}

	/**
	 * What the heir arm did on one seat, as a column.
	 *
	 * @param taken whether the declared rule chose this arm at all — false is the by-position
	 *        opening, which is a seat nobody has ever held, a holder the ledger has forgotten, or an
	 *        office that does not declare the bit (§6)
	 * @param gathered the generation the walk stopped at, which is who the pick was made over
	 * @param reached how many descendants the walk examined. <b>Zero and "every one of them was
	 *        refused" are the two states this column exists to separate</b>
	 * @param refusals what refused each of the rest, by gate, in the order first seen — plus the two
	 *        dispositions that are not gates at all, a dead child and one the ledger cannot produce
	 */
	private record Heir(boolean taken, List<FigureId> gathered, int reached,
			Map<String, Integer> refusals) {
		static Heir notTaken() {
			return new Heir(false, List.of(), 0, Map.of());
		}

		String column() {
			if (!taken) {
				return "n/a";
			}

			if (!gathered.isEmpty()) {
				return "-";
			}

			if (reached == 0) {
				return "no_children";
			}

			StringBuilder written = new StringBuilder();

			for (Map.Entry<String, Integer> refusal : refusals.entrySet()) {
				written.append(written.isEmpty() ? "" : "+")
						.append(refusal.getKey()).append('x').append(refusal.getValue());
			}

			return written.toString();
		}
	}

	/**
	 * The production arms, with every answer described as it is given.
	 *
	 * <p>It decides nothing. Both methods hand the opening to the real cascade and report what came
	 * back, and the two recomputations around them ({@link Observer#heir}, {@link RosterTier#pool})
	 * are pure and spend no randomness — so the world this observes is the world that would have run
	 * without it.
	 *
	 * <p><b>The drain and the residue are two calls about one seat</b> (§4.3, §4.4), so the heir
	 * walk that produced nothing is held against the seat's id until the cascade fills it — which is
	 * how a row can say that a stranger was minted into a seat whose heirs were all refused for
	 * membership. The entry is per seat rather than per year because the residue answers in the same
	 * pass; a seat left vacant is counted and dropped, and the next year's drain opens a fresh one.
	 */
	private static final class ObservedFill implements SeatFill {
		private final SeatFill real;
		private final Draws draws;
		private final Observer observer;
		private final Tally tally;
		private final Map<SeatId, Heir> drained = new LinkedHashMap<>();

		private ObservedFill(SeatFill real, Draws draws, Observer observer, Tally tally) {
			this.real = real;
			this.draws = draws;
			this.observer = observer;
			this.tally = tally;
		}

		@Override
		public Optional<FigureId> byDeclaredRule(Opening opening, Optional<FigureView> departing) {
			Heir heir = observer.heir(opening, departing);

			long spent = draws.count();
			Optional<FigureId> answer = real.byDeclaredRule(opening, departing);
			spent = draws.count() - spent;

			if (answer.isEmpty()) {
				// Held for the residue's turn at the same seat in this same pass.
				drained.put(opening.seat().id(), heir);
				return answer;
			}

			// The heir arm falls through into the by-position arm on a dry search (§1.6), so which
			// of the two answered is which list the answer is in — not which one was asked.
			boolean byDescent = heir.gathered().contains(answer.get());

			if (heir.taken() && !heir.gathered().isEmpty() && !byDescent) {
				throw new IllegalStateException("the declared rule seated " + answer.get().display()
						+ " in " + opening + ", who is not in the generation the census's walk "
						+ "gathered; the arm column is describing another search");
			}

			tally.fill(opening,
					byDescent ? SuccessionCensus.Arm.HEIR : SuccessionCensus.Arm.BY_POSITION,
					answer.get(), heir.column(), -1, spent);
			return answer;
		}

		@Override
		public Optional<FigureId> byCascade(Opening opening) {
			Heir heir = drained.remove(opening.seat().id());
			int pool = RosterTier.pool(opening, observer.roster(), observer.candidates(),
					observer.races()).size();

			int named = observer.ledger().size();
			long spent = draws.count();
			Optional<FigureId> answer = real.byCascade(opening);
			spent = draws.count() - spent;

			// A mint is one operation with a debit in it (§S3.4), so the ledger growing is the fact
			// that tier 3 answered rather than tier 2 — read, not inferred from the figure's shape.
			boolean minted = observer.ledger().size() > named;
			String gates = heir == null ? "n/a" : heir.column();

			if (answer.isEmpty()) {
				tally.vacancy();
				return answer;
			}

			if (minted && pool > 0) {
				throw new IllegalStateException("tier 3 minted into " + opening + " while the "
						+ "census's tier 2 pool held " + pool + "; tier 2 fills whenever its pool "
						+ "holds anybody, so one of the two pools is not the other's (§7.2)");
			}

			if (!minted && pool == 0) {
				throw new IllegalStateException("tier 2 seated " + answer.get().display() + " in "
						+ opening + " out of a pool the census reads as empty (§7.2)");
			}

			tally.fill(opening,
					minted ? SuccessionCensus.Arm.TIER_3 : SuccessionCensus.Arm.TIER_2,
					answer.get(), gates, pool, spent);
			return answer;
		}
	}

	/**
	 * The year's stream, counted.
	 *
	 * <p>Every abstract draw is counted and the defaults are not, because the defaults route through
	 * them: {@code nextIntBetweenInclusive} is one {@code nextInt}, and counting both would count it
	 * twice. {@link #fork()} and {@link #forkPositional()} are handed through uncounted and
	 * unwrapped — nothing in the arms forks, and a wrapper that pretended otherwise would report a
	 * number for a stream this never sees.
	 */
	private static final class Draws implements RandomSource {
		private final RandomSource delegate;
		private final Tally tally;

		private Draws(RandomSource delegate, Tally tally) {
			this.delegate = delegate;
			this.tally = tally;
		}

		long count() {
			return tally.draws;
		}

		private void drew() {
			tally.draws++;
		}

		@Override
		public RandomSource fork() {
			return delegate.fork();
		}

		@Override
		public PositionalRandomFactory forkPositional() {
			return delegate.forkPositional();
		}

		@Override
		public void setSeed(long seed) {
			delegate.setSeed(seed);
		}

		@Override
		public int nextInt() {
			drew();
			return delegate.nextInt();
		}

		@Override
		public int nextInt(int bound) {
			drew();
			return delegate.nextInt(bound);
		}

		@Override
		public long nextLong() {
			drew();
			return delegate.nextLong();
		}

		@Override
		public boolean nextBoolean() {
			drew();
			return delegate.nextBoolean();
		}

		@Override
		public float nextFloat() {
			drew();
			return delegate.nextFloat();
		}

		@Override
		public double nextDouble() {
			drew();
			return delegate.nextDouble();
		}

		@Override
		public double nextGaussian() {
			drew();
			return delegate.nextGaussian();
		}
	}

	// ---- what is written down ----

	/** The rows, and the three counts no row carries. */
	private static final class Tally {
		private final List<SuccessionCensus.Fill> fills = new ArrayList<>();
		private long draws;
		private int offers;
		private int vacated;

		void fill(Opening opening, SuccessionCensus.Arm arm, FigureId figure, String gate, int pool,
				long spent) {
			offers++;
			fills.add(new SuccessionCensus.Fill(opening.year(), entity(opening),
					opening.seat().office(), opening.seat().index(), arm, figure.uuid(), gate, pool,
					spent));
		}

		/**
		 * A seat offered to the cascade and left empty — tier 4, stated as a number (§7.5).
		 *
		 * <p>Not a row, because §11's file is of fills. It is counted because the seats that stay
		 * vacant are one of the totals owed, and because a run that fills every censused seat
		 * identically and leaves a different number of them empty has moved.
		 */
		void vacancy() {
			offers++;
			vacated++;
		}

		/**
		 * The entity whose seat this is, as the file records it.
		 *
		 * <p>Refuses anything but a civilization, which is what the world tier steps:
		 * {@code CivSuccession#at} answers for a {@code CivId} and returns an absence for every other
		 * kind, so the day a government store lands this throws rather than writing two kinds of
		 * entity under one column and leaving the census to be read as though they were one.
		 */
		private static UUID entity(Opening opening) {
			if (opening.seat().entity() instanceof CivId civ) {
				return civ.uuid();
			}

			throw new IllegalStateException("the world tier filled a seat of "
					+ opening.seat().entity().display() + ", which is not a civilization; the "
					+ "census records one entity kind and this row would be indistinguishable from "
					+ "a civilization's (§A4.1)");
		}
	}

	private static void bump(Map<String, Integer> counts, String key) {
		counts.merge(key, 1, Integer::sum);
	}

	/**
	 * What a regeneration says it wrote, so the changelog line beside it can be written from it.
	 *
	 * <p>These are the folds the file deliberately does not carry: the arm shares and the drain
	 * V10.3 is owed, what the heir arm met, and the tier 2 pool each mint was made against. All of
	 * them are recomputable from the rows, which is why they are logged here and not written there.
	 *
	 * <p><b>The shares are taken over offers rather than over fills</b>, because the seat nobody
	 * took is the finding: a share of the 402 rows cannot say that 72 offers came back empty, since
	 * a tier 4 exit writes no row (§7.5). For the same reason the drain is reported per rung — what
	 * the founding took against what the promotions did — rather than as one total, and the count of
	 * settlements standing at zero is beside it, because a drain is only legible against the stock
	 * it was taken from.
	 */
	private static void report(SuccessionCensus census) {
		LOGGER.info("{} at {}", census.describe(), census.dials());
		LOGGER.info("  seats {} — {} held, {} vacant; {} offers, {} left empty; {} draws",
			census.totals().seats(), census.totals().held(),
			census.totals().seats() - census.totals().held(), census.totals().offers(),
			census.totals().vacated(), census.totals().draws());

		Map<String, Integer> arms = new LinkedHashMap<>();
		Map<String, Integer> gates = new LinkedHashMap<>();
		Map<String, Integer> mintPools = new LinkedHashMap<>();

		for (SuccessionCensus.Arm arm : SuccessionCensus.Arm.values()) {
			arms.put(arm.key(), 0);
		}

		for (SuccessionCensus.Fill fill : census.fills()) {
			arms.merge(fill.arm().key(), 1, Integer::sum);
			bump(gates, fill.gate());

			if (fill.arm() == SuccessionCensus.Arm.TIER_3) {
				bump(mintPools, "pool=" + fill.pool());
			}
		}

		int mints = arms.getOrDefault(SuccessionCensus.Arm.TIER_3.key(), 0);

		LOGGER.info("  arm shares (V10.3) over {} offers: {}, vacant={}",
			census.totals().offers(), arms, census.totals().vacated());
		LOGGER.info("  heir gate over the fills: {}", gates);
		LOGGER.info("  tier 2 pool at each mint: {}", mintPools);

		int withdrawn = 0;
		int established = 0;
		int drained = 0;

		for (SuccessionCensus.Drain site : census.drain().values()) {
			withdrawn += site.withdrawn();
			established += site.established();

			if (site.withdrawn() >= site.established()) {
				drained++;
			}
		}

		// Per rung (V10.3): the pools' counter holds the founding's ten as well as every promotion,
		// so what the founding took is the remainder rather than a constant read from anywhere —
		// which makes it a check on the rows, and it should be ten a settlement.
		LOGGER.info("  drain: {} withdrawn of {} established across {} settlements = {} the founding "
				+ "took + {} the promotions did; {} settlements at zero",
			withdrawn, established, census.drain().size(), withdrawn - mints, mints, drained);
	}
}
