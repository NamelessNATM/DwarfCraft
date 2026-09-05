package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.DeityId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedRaces;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * V7.2's done-criterion (§60.5, §7.2, §10): tier 2 of the residue cascade — the pool off the
 * entity's roster, and the pick over it.
 *
 * <h2>Three claims, and the third is the one with a trap under it</h2>
 *
 * <p><b>The winner is not the first eligible figure.</b> There is no score and no ordering in this
 * tier; roster order is inert precisely because the draw is uniform over the same multiset, which is
 * §2.2's correction to F3.2 in the place it was wrong. Asserted by running one stream forward rather
 * than by varying seeds — V4.3's trap, recorded twice already: a legacy source's first value over a
 * small pool is constant across small seeds, so a seed-varying fixture reports a first-eligible pick
 * as uniform and a uniform draw as first-eligible depending on which way the scramble fell.
 *
 * <p><b>A single candidate spends no draw</b>, which is DF's {@code n <= 1} branch never reaching
 * the generator rather than a uniform draw over a pool of one — asserted by stream position, because
 * a pool of one answers with the same person either way and an assertion on the returned id measures
 * nothing.
 *
 * <p><b>And the "holds no office" filter is asserted separately from the precedence gate.</b> V5.2
 * established that the two are different rules that agree on every case this tree can produce — one
 * says <em>one seat each</em> and the other says <em>only move up</em> — so the fixture that
 * separates them is a candidate holding an office <em>junior</em> to the seat: the gate list admits
 * them and this pool refuses them, and both halves are asserted, in the file that owns each rule.
 * {@code EachGateIsAssertedAgainstItsOwnProducerTest} holds the other side of the same pair.
 *
 * <h2>The pool builder is not the gate list, and the fixture drives it as its own thing</h2>
 *
 * <p>The fast path never calls the eligibility predicate (§1.4), so nothing here goes through
 * {@link CandidateGates} except the two assertions that exist to show the two are separate. Every
 * filter is driven from the producer that writes its input — the race file's {@code adult_age}, the
 * profession the mint wrote, the death the ledger recorded, the seats standing mid-pass — for
 * {@code EachGateIsAssertedAgainstItsOwnProducerTest}'s reason: each of them agrees with "was minted
 * recently" on a fixture built by hand.
 */
class TheRosterPoolIsTheLivingWhoHoldNothingTest {
	private static final long SEED = 0x7_2005_7E12L;

	private static final RegionId REGION = RegionId.of(SEED, 2, -3);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);
	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	/** A god, which is what a religion is in this tree: the entity a worship link names (§59.7). */
	private static final DeityId ARMOK = DeityId.of(MOUNTAINHOME, 0);

	private static final Identifier BROKER = dwarfcraft("broker");
	private static final Identifier DIPLOMAT = dwarfcraft("diplomat");
	private static final Identifier MONARCH = dwarfcraft("monarch");

	/** The shipped table, because precedence is a number a template declares and not one we pick. */
	private static final Offices TABLE = ShippedOffices.load();

	/** The shipped peoples, because childhood is the threshold {@code race/dwarf.json} declares. */
	private static final Races PEOPLES = ShippedRaces.load();

	private static final Race DWARVES = PEOPLES.get(TestRaces.DWARF).orElseThrow();

	private static final int YEAR = 240;
	private static final int BORN_LONG_AGO = 100;

	/**
	 * <b>The pick is uniform over the pool, so the winner is not the first eligible figure.</b> One
	 * stream run forward over a roster of three: a tier that took position 0, the eldest, or the
	 * first the roster names would seat one person 64 times.
	 */
	@Test
	void theWinnerIsNotTheFirstEligibleFigure() {
		World world = new World();
		FigureId first = world.member();
		FigureId second = world.member();
		FigureId third = world.member();

		Set<FigureId> seated = new LinkedHashSet<>();
		RandomSource random = RandomSource.create(SEED);

		for (int draw = 0; draw < 64; draw++) {
			world.fill(BROKER, random).ifPresent(seated::add);
		}

		assertEquals(Set.of(first, second, third), seated,
				"64 draws down one stream seated " + seated.size() + " of the 3 roster members. A "
						+ "pick that is always the same name is the first-eligible pick §2.2 "
						+ "corrected F3.2 for: roster order is inert because the draw is uniform "
						+ "over the same multiset, not because the order is chosen carefully");
	}

	/** And the pool is the roster's own order, so two runs of one world draw over one sequence. */
	@Test
	void thePoolIsInTheRostersOwnOrder() {
		World world = new World();
		List<FigureId> minted = List.of(world.member(), world.member(), world.member());

		assertEquals(minted, world.pool(BROKER),
				"the pool reordered the roster. The draw is uniform over positions, so a pass that "
						+ "enumerated a roster differently would seat a different person from the "
						+ "same seed and §11's census would go red with nothing to point at");
	}

	/**
	 * <b>§10.1: a single candidate spends nothing.</b> Asserted as stream parity — the source handed
	 * to the tier is compared afterwards against an untouched one of the same seed, because the
	 * outcome is the same whether or not a draw was spent and an assertion on it would pass for a
	 * tier that drew.
	 */
	@Test
	void aSingleCandidateSpendsNoDraw() {
		World world = new World();
		FigureId only = world.member();

		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.of(only), world.fill(BROKER, spent),
				"the one eligible roster member did not take the seat");
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
				"the tier spent a draw on a pool of one. DF's n <= 1 branch never reaches the "
						+ "generator, and §11's parity census measures a world where that is every "
						+ "seat (§10.1)");
	}

	/** One <em>survivor</em> of a roster of four is still one, so the three refused cost nothing. */
	@Test
	void oneSurvivorOfSeveralStillSpendsNothing() {
		World world = new World();

		world.child();
		FigureId only = world.member();
		world.dead();
		world.priest();

		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.of(only), world.fill(BROKER, spent));
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
				"the tier drew over the roster rather than over the pool it admitted");
	}

	/** The counterpart: two candidates do move the stream, so the pick is a draw and not a position. */
	@Test
	void severalCandidatesSpendADraw() {
		World world = new World();

		world.member();
		world.member();

		RandomSource spent = RandomSource.create(SEED);

		assertTrue(world.fill(BROKER, spent).isPresent());
		assertTrue(
				RandomSource.create(SEED).nextInt(Integer.MAX_VALUE) != spent
						.nextInt(Integer.MAX_VALUE),
				"the tier took one of two roster members without touching the stream, so the pick "
						+ "is positional rather than a draw (§10.2)");
	}

	/** The same seed seats the same person, or the pass is not reproducible (§11). */
	@Test
	void theSameSeedSeatsTheSamePerson() {
		World world = new World();

		world.member();
		world.member();

		Optional<FigureId> once = world.fill(BROKER, RandomSource.create(SEED));

		assertEquals(once, world.fill(BROKER, RandomSource.create(SEED)));
		assertTrue(once.isPresent(),
				"the fixture seated nobody twice, which agrees for the wrong reason");
	}

	/** An empty pool is tier 3's opening (§7.3), and it costs nothing to reach. */
	@Test
	void anEmptyPoolAnswersWithNobodyAndSpendsNothing() {
		World world = new World();

		world.child();
		world.dead();

		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.empty(), world.fill(BROKER, spent),
				"a roster of a child and a corpse filled the seat");
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
				"a draw was spent on a pool nobody was in");
	}

	/**
	 * <b>The roster keeps its dead and the pool is of the living</b> — the tier's own test, because
	 * the roster seam cannot filter: membership is cumulative, and a seam that dropped the dead would
	 * be a second definition of who belongs to a polity from the one that decides whether it has
	 * dissolved.
	 */
	@Test
	void theDeadAreOnTheRosterAndOutOfThePool() {
		World world = new World();
		FigureId living = world.member();
		FigureId buried = world.dead();

		assertTrue(world.membersOf(MOUNTAINHOME).contains(buried),
				"the fixture's roster dropped its dead, so the filter under test was never asked");
		assertEquals(List.of(living), world.pool(BROKER));
	}

	/** Childhood is the people's own {@code adult_age}, read against the year the pass is running. */
	@Test
	void childrenAreOutOfThePoolAtTheirPeoplesOwnThreshold() {
		World world = new World();
		FigureId justOldEnough = world.bornIn(YEAR - DWARVES.adultAge(), ActorDrafts.UNEXPLAINED);
		FigureId oneYearShort = world.bornIn(YEAR - DWARVES.adultAge() + 1, ActorDrafts.UNEXPLAINED);

		assertEquals(List.of(justOldEnough), world.pool(BROKER),
				"a dwarf on the wrong side of " + DWARVES.adultAge() + " was drawn for an office. "
						+ "The boundary is the race file's, which is the same one the marriage gate "
						+ "and §6.2 read, so nothing can disagree about the year it falls on");
		assertFalse(world.pool(BROKER).contains(oneYearShort));
	}

	/** And it is the year being run, not a clock: a region catching up seats that year's adults. */
	@Test
	void childhoodIsAskedAboutTheYearBeingRun() {
		World world = new World();
		FigureId born = world.bornIn(200, ActorDrafts.UNEXPLAINED);

		assertEquals(List.of(), world.pool(BROKER, MOUNTAINHOME, 210));
		assertEquals(List.of(born), world.pool(BROKER, MOUNTAINHOME, 200 + DWARVES.adultAge()));
	}

	/** A religious profession is refused a polity's offices, and it is the mint's id being read. */
	@Test
	void aPriestIsOutOfAPolitysPool() {
		World world = new World();
		FigureId priest = world.priest();
		FigureId anybody = world.member();

		assertEquals(List.of(anybody), world.pool(BROKER),
				"the villager who claimed a brewing stand was drawn for a civilization's office");
		assertFalse(world.pool(BROKER).contains(priest));
	}

	/**
	 * And the exception, which is the one place this filter and §6.2's gate must not fork: a
	 * religion's own offices are exactly who a priest is eligible for, and both paths read one
	 * definition of what a religion is.
	 */
	@Test
	void aPriestIsInAReligionsPool() {
		World world = new World();
		FigureId priest = world.priest(ARMOK);

		assertEquals(List.of(priest), world.pool(BROKER, ARMOK, YEAR),
				"a priest was refused by a religion's own pool. A god is the entity a worship link "
						+ "names and is what a religion is here; refusing them is a seat no religion "
						+ "could ever fill (§7.2, §6.2)");
	}

	/**
	 * <b>§7.4's trap, from the side that owns the pool filter.</b> The diplomat is junior to the
	 * broker, so the gate list admits the move as a promotion — and this tier refuses it anyway,
	 * because its rule is one seat each rather than only move up. Both halves are asserted here: an
	 * assertion on the pool alone would pass for a tier that had quietly become the precedence gate.
	 */
	@Test
	void theHoldsNoOfficeFilterIsNotThePrecedenceGate() {
		World world = new World();
		FigureId diplomat = world.member();
		Opening opening = opening(BROKER, MOUNTAINHOME, YEAR, world.seat(DIPLOMAT, diplomat));

		assertTrue(CandidateGates.admits(world.at(diplomat).orElseThrow(), opening, PEOPLES, TABLE),
				"the gate list refused the holder of a junior office the seat above it. The two "
						+ "rules are only separable where they disagree, and this is the case (§7.4)");
		assertEquals(List.of(), RosterTier.pool(opening, world, world, PEOPLES),
				"tier 2 drew somebody who already holds an office. Its filter is \"no office at "
						+ "all\" and not \"no senior office\" — the precedence rejection is the gate "
						+ "list's rule, and V5.2 established the two agree on shipped data by "
						+ "accident rather than by construction (§7.4)");
	}

	/** A senior office is refused too, which is where the two rules agree and prove nothing. */
	@Test
	void aSeniorOfficeholderIsRefusedByBothRulesAndSaysNothingAboutEither() {
		World world = new World();
		FigureId monarch = world.member();
		Opening opening = opening(BROKER, MOUNTAINHOME, YEAR, world.seat(MONARCH, monarch));

		assertFalse(CandidateGates.admits(world.at(monarch).orElseThrow(), opening, PEOPLES, TABLE));
		assertEquals(List.of(), RosterTier.pool(opening, world, world, PEOPLES));
	}

	/** And somebody sitting in nothing is drawn, or the filter above agrees for the wrong reason. */
	@Test
	void aRosterMemberHoldingNothingIsInThePool() {
		World world = new World();
		FigureId diplomat = world.member();
		FigureId free = world.member();

		assertEquals(List.of(free),
				RosterTier.pool(opening(BROKER, MOUNTAINHOME, YEAR, world.seat(DIPLOMAT, diplomat)),
						world, world, PEOPLES));
	}

	/**
	 * <b>The winner is erased from the pool, and the erasure is the office filter reading the seats
	 * mid-pass.</b> The seat the tier just filled is held by the time the next seat of the same pass
	 * asks, so the same person is not drawn twice — which is the rule DF keeps as a vector and we
	 * keep as the one filter, so the two cannot come to disagree.
	 */
	@Test
	void theWinnerIsErasedFromTheNextSeatsPool() {
		World world = new World();

		world.member();
		world.member();

		FigureId seated = world.fill(BROKER, RandomSource.create(SEED)).orElseThrow();

		assertFalse(
				RosterTier.pool(opening(DIPLOMAT, MOUNTAINHOME, YEAR, world.seat(BROKER, seated)),
						world, world, PEOPLES).contains(seated),
				"the figure this pass seated two seats ago was offered a second one. §4.4 keeps the "
						+ "drain and the residue in one body precisely so the mid-pass seat list "
						+ "carries this across, and the filter is where the erasure happens (§7.2)");
	}

	/**
	 * <b>Membership is not asked, because the pool is the roster.</b> A figure that reaches the tier
	 * is on the entity's roster by construction, and one that is not is unreachable from it — so a
	 * tier re-asking the member gate would be reading the same fact twice through a table it was not
	 * handed.
	 */
	@Test
	void membershipIsNotAskedBecauseTheRosterIsTheAnswer() {
		World world = new World();
		FigureId untied = world.untied();

		assertEquals(List.of(untied), world.pool(BROKER),
				"the pool refused somebody the roster names. Membership is what the roster is, and "
						+ "the link table is the gate list's producer rather than this tier's (§7.2)");
	}

	/**
	 * A stub is refused rather than passed: it carries no race and no profession, so the two
	 * questions that keep children and priests out of thrones cannot be asked of one at all. The same
	 * refusal {@link Gate#STRIPPED_RECORD} is, reached without a gate list.
	 */
	@Test
	void aStrippedRecordIsRefused() {
		World world = new World();
		FigureId stripped = world.stripped();
		FigureId whole = world.member();

		assertEquals(List.of(whole), world.pool(BROKER),
				"a stub was drawn for an office. Nothing is known about them, and that is not a "
						+ "qualification (§6.2, and this path runs no gate list to say so)");
		assertFalse(world.pool(BROKER).contains(stripped));
	}

	/** A roster naming somebody the world can no longer produce skips them: the drain's degrade. */
	@Test
	void anUnproducibleMemberIsSkippedRatherThanThrownOver() {
		World world = new World();
		FigureId forgotten = world.forgotten();
		FigureId known = world.member();

		assertEquals(List.of(known), world.pool(BROKER));
		assertFalse(world.pool(BROKER).contains(forgotten));
	}

	/** And one named twice is one candidate, or the draw is not uniform over people. */
	@Test
	void aMemberNamedTwiceIsOneCandidate() {
		World world = new World();
		FigureId once = world.member();

		world.names(once);

		assertEquals(List.of(once), world.pool(BROKER));
	}

	/** A people the scope cannot describe is a loud failure, not a member admitted or refused. */
	@Test
	void aPeopleTheScopeCannotDescribeFailsLoudly() {
		World world = new World();

		world.member();

		IllegalStateException thrown = assertThrows(IllegalStateException.class,
				() -> RosterTier.pool(opening(BROKER, MOUNTAINHOME, YEAR), world, world,
						Races.EMPTY));

		assertTrue(thrown.getMessage().contains("adulthood threshold"), thrown.getMessage());
	}

	/** The seat being filled, with {@code standing} already seated beside it. */
	private static Opening opening(Identifier office, EntityId entity, int year, Seat... standing) {
		Seat.Vacant vacancy = Seat.materialised(entity, office, 0).activated();
		List<Seat> seats = new ArrayList<>();

		seats.add(vacancy);
		seats.addAll(List.of(standing));

		return new Opening(vacancy, TABLE.get(office).orElseThrow(), seats, year);
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/** The ledger, the roster and the candidate seam, so that every fixture is somebody minted. */
	private final class World implements Roster, Candidates {
		private static final Name NAME = new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("iron"), dwarfcraft("noun"))));

		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger figures;
		private final Map<FigureId, Candidate> known = new HashMap<>();
		private final List<FigureId> roster = new ArrayList<>();

		private int minted;

		private World() {
			pools.establish(ORIGIN, TestRaces.DWARF, 4096);
			figures = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
					new PooledRegionStorage(pools));
		}

		@Override
		public List<FigureId> membersOf(EntityId entity) {
			return List.copyOf(roster);
		}

		@Override
		public Optional<Candidate> at(FigureId figure) {
			return Optional.ofNullable(known.get(figure));
		}

		private Optional<FigureId> fill(Identifier office, RandomSource random) {
			return RosterTier.fill(opening(office, MOUNTAINHOME, YEAR), this, this, PEOPLES, random);
		}

		private List<FigureId> pool(Identifier office) {
			return pool(office, MOUNTAINHOME, YEAR);
		}

		private List<FigureId> pool(Identifier office, EntityId entity, int year) {
			return RosterTier.pool(opening(office, entity, year), this, this, PEOPLES);
		}

		private Seat seat(Identifier office, FigureId holder) {
			return Seat.materialised(MOUNTAINHOME, office, 1).activated().install(holder);
		}

		/** Somebody on the roster with nothing any filter has to say about them. */
		private FigureId member() {
			return bornIn(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);
		}

		private FigureId child() {
			return bornIn(YEAR - DWARVES.adultAge() + 1, ActorDrafts.UNEXPLAINED);
		}

		private FigureId priest() {
			return bornIn(BORN_LONG_AGO, ReligiousProfessions.CLERIC);
		}

		private FigureId priest(EntityId entity) {
			Figure figure = mint(BORN_LONG_AGO, ReligiousProfessions.CLERIC);

			return remember(new Candidate(figure,
					List.of(FigureEntityLink.member(figure.id(), entity))));
		}

		/** Somebody the history holds no tie for, whom the roster names all the same. */
		private FigureId untied() {
			return remember(Candidate.of(mint(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED)));
		}

		private FigureId dead() {
			Figure figure = new ProfessionMint(figures).professionTaken(ORIGIN,
					FigureDraft
							.living(next(), NAME, TestRaces.DWARF, BORN_LONG_AGO,
									ActorDrafts.UNEXPLAINED, Optional.of(ORIGIN), Genome.EMPTY)
							.died(YEAR - 1, dwarfcraft("old_age")));

			return remember(candidate(figure));
		}

		/** Somebody stripped to their stub, which is a record that resolves and carries less. */
		private FigureId stripped() {
			Figure figure = mint(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);
			Tombstone stub = Tombstone.of(figure, Optional.empty());

			return remember(new Candidate(stub,
					List.of(FigureEntityLink.member(stub.id(), MOUNTAINHOME))));
		}

		/** Somebody the roster names and the world can no longer produce at all. */
		private FigureId forgotten() {
			FigureId figure = next();

			roster.add(figure);
			return figure;
		}

		private FigureId bornIn(int birthYear, Identifier profession) {
			return remember(candidate(mint(birthYear, profession)));
		}

		private Candidate candidate(Figure figure) {
			return new Candidate(figure,
					List.of(FigureEntityLink.member(figure.id(), MOUNTAINHOME)));
		}

		private Figure mint(int birthYear, Identifier profession) {
			return new ProfessionMint(figures).professionTaken(ORIGIN, FigureDraft.living(next(),
					NAME, TestRaces.DWARF, birthYear, profession, Optional.of(ORIGIN), Genome.EMPTY));
		}

		private FigureId remember(Candidate candidate) {
			known.put(candidate.id(), candidate);
			return names(candidate.id());
		}

		/** The roster naming a figure, again if it already does. */
		private FigureId names(FigureId figure) {
			roster.add(figure);
			return figure;
		}

		private FigureId next() {
			return FigureId.of(REGION, minted++);
		}
	}
}
