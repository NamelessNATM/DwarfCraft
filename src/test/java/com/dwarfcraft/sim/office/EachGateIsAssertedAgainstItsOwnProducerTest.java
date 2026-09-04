package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * V5.1's done-criterion (§6.2): the four built gates, each asserted against the thing that writes
 * its input rather than against a hand-made value.
 *
 * <h2>Why the producers matter here more than usual</h2>
 *
 * <p>§7.4 records the trap this suite is shaped around. <b>The precedence rejection and the "holds
 * no office" pool filter agree on every case this tree can currently produce</b>, and they are
 * different rules — so a gate list tested through one fixture would be found, on the day a pool
 * admitted an officeholder, to have been agreeing by accident for three hundred years. The same
 * shape sits under the other three: childhood agrees with "was born recently", membership agrees
 * with "the founding minted them", a religious profession agrees with "nothing worldgen writes".
 * Each gate is therefore driven from its own producer — the race file's {@code adult_age}, the
 * profession the mint wrote, the {@link FigureEntityLink} the founding writes, and the office
 * template's precedence — and each refusal is asserted by name rather than by a false.
 */
class EachGateIsAssertedAgainstItsOwnProducerTest {
	private static final long SEED = 0x60A7_0051L;

	private static final RegionId REGION = RegionId.of(SEED, 1, -1);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final CivId NEIGHBOUR = CivId.of(SEED, 1);

	/** A god, which is what a religion is in this tree: the entity a worship link names (§59.7). */
	private static final DeityId ARMOK = DeityId.of(MOUNTAINHOME, 0);

	private static final Identifier MONARCH = dwarfcraft("monarch");
	private static final Identifier HAMMERER = dwarfcraft("hammerer");
	private static final Identifier LASHER = dwarfcraft("lasher");
	private static final Identifier BROKER = dwarfcraft("broker");
	private static final Identifier DIPLOMAT = dwarfcraft("diplomat");

	/** The shipped table, because precedence is a number a template declares and not one we pick. */
	private static final Offices TABLE = ShippedOffices.load();

	/** The shipped peoples, because childhood is the threshold {@code race/dwarf.json} declares. */
	private static final Races PEOPLES = ShippedRaces.load();

	private static final Race DWARVES = PEOPLES.get(TestRaces.DWARF).orElseThrow();

	private static final int YEAR = 240;

	/** Old enough that no gate but the one under test has anything to say about them. */
	private static final int BORN_LONG_AGO = 100;

	/**
	 * <b>The child gate, against the race file.</b> The boundary is not a number this test knows: it
	 * is read out of the loaded people and the two candidates are placed on either side of it, so a
	 * pack moving {@code adult_age} moves both fixtures and a gate that stopped reading the people
	 * fails whichever way it was rewritten.
	 */
	@Test
	void theChildGateIsThePeoplesOwnAdulthood() {
		World world = new World();
		int adulthood = DWARVES.adultAge();

		Candidate tooYoung = world.member(YEAR - adulthood + 1, ActorDrafts.UNEXPLAINED);
		Candidate justOldEnough = world.member(YEAR - adulthood, ActorDrafts.UNEXPLAINED);

		assertEquals(Optional.of(Gate.CHILD),
				CandidateGates.refusal(tooYoung, opening(BROKER), PEOPLES, TABLE),
				"a dwarf one year under " + adulthood + " was admitted to an office");
		assertEquals(Optional.empty(),
				CandidateGates.refusal(justOldEnough, opening(BROKER), PEOPLES, TABLE),
				"a dwarf of exactly their people's adult age was refused; adulthood opens at the "
						+ "threshold rather than after it (§C2, Race#adultAge)");
	}

	/**
	 * And the same gate reads the <em>year of the pass</em>, not a clock: a region catching up seats
	 * the people who were adults in year 40, out of the same records.
	 */
	@Test
	void theChildGateIsAskedAboutTheYearBeingRun() {
		World world = new World();
		Candidate born = world.member(200, ActorDrafts.UNEXPLAINED);

		assertEquals(Optional.of(Gate.CHILD),
				CandidateGates.refusal(born, opening(BROKER, MOUNTAINHOME, 200 + 10), PEOPLES, TABLE));
		assertEquals(Optional.empty(), CandidateGates.refusal(born,
				opening(BROKER, MOUNTAINHOME, 200 + DWARVES.adultAge()), PEOPLES, TABLE));
	}

	/**
	 * <b>The religious-profession gate, against the mint.</b> Both candidates come through
	 * {@link ProfessionMint}, which is the one door a profession is written by (§S3.2), and the only
	 * difference between them is the id it wrote.
	 */
	@Test
	void theReligiousProfessionGateReadsWhatTheMintWrote() {
		World world = new World();

		Candidate priest = world.member(BORN_LONG_AGO, ReligiousProfessions.CLERIC);
		Candidate anybody = world.member(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);

		assertEquals(Optional.of(Gate.RELIGIOUS_PROFESSION),
				CandidateGates.refusal(priest, opening(BROKER), PEOPLES, TABLE));
		assertEquals(Optional.empty(),
				CandidateGates.refusal(anybody, opening(BROKER), PEOPLES, TABLE),
				"the profession worldgen writes for everybody it mints is not a religious one, so "
						+ "this gate must admit every figure the founding produces");
	}

	/** And the exception: a religion's own offices are exactly who a priest is eligible for. */
	@Test
	void aPriestIsRefusedByAPolityAndAdmittedByAReligion() {
		World world = new World();
		Candidate priest = world.member(BORN_LONG_AGO, ReligiousProfessions.CLERIC, ARMOK);

		assertEquals(Optional.of(Gate.RELIGIOUS_PROFESSION), CandidateGates.refusal(
				world.member(BORN_LONG_AGO, ReligiousProfessions.CLERIC), opening(BROKER), PEOPLES,
				TABLE));
		assertEquals(Optional.empty(),
				CandidateGates.refusal(priest, opening(BROKER, ARMOK, YEAR), PEOPLES, TABLE),
				"a god is the entity a worship link names and is what a religion is here; a priest "
						+ "refused by it would be a seat no religion could ever fill (§6.2)");
	}

	/**
	 * <b>The member gate, against the link the founding writes.</b> Four candidates, identical
	 * records, differing only in what {@link FigureEntityLink} says they are to the entity — and one
	 * of the four is the case that makes the gate read the kind rather than the entity: a foreigner
	 * who worships the civilization's god is on the same link list at their own strength.
	 */
	@Test
	void theMemberGateReadsTheLinkTheFoundingWrites() {
		World world = new World();

		Candidate stranger = Candidate.of(world.mint(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED));
		Candidate foreigner = world.tied(BORN_LONG_AGO,
				figure -> FigureEntityLink.member(figure, NEIGHBOUR));
		Candidate worshipper = world.tied(BORN_LONG_AGO,
				figure -> FigureEntityLink.worship(figure, ARMOK, 50));
		Candidate citizen = world.member(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);

		assertEquals(Optional.of(Gate.MEMBERSHIP),
				CandidateGates.refusal(stranger, opening(BROKER), PEOPLES, TABLE));
		assertEquals(Optional.of(Gate.MEMBERSHIP),
				CandidateGates.refusal(foreigner, opening(BROKER), PEOPLES, TABLE),
				"a member of another civilization was seated in this one's office");
		assertEquals(Optional.of(Gate.MEMBERSHIP),
				CandidateGates.refusal(worshipper, opening(BROKER), PEOPLES, TABLE),
				"a worship link is not a membership: a civilization whose gods foreigners pray to "
						+ "would seat them (§59.7)");
		assertEquals(Optional.empty(),
				CandidateGates.refusal(citizen, opening(BROKER), PEOPLES, TABLE));
	}

	/** And a candidate assembled out of one person's record and another's ties is not a candidate. */
	@Test
	void aCandidateCannotBeGivenSomebodyElsesTies() {
		World world = new World();
		Figure one = world.mint(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);
		Figure other = world.mint(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);

		IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
				() -> new Candidate(one, List.of(FigureEntityLink.member(other.id(), MOUNTAINHOME))));

		assertTrue(thrown.getMessage().contains("somebody else's tie"), thrown.getMessage());
	}

	/**
	 * <b>The precedence gate, against the office templates.</b> Three pairs out of the shipped
	 * table, and the middle one is the whole rule: the monarch may not step down into the broker's
	 * seat, the diplomat may move up into it, and two offices of equal rank are not a promotion.
	 */
	@Test
	void thePrecedenceGateReadsTheNumberTheTemplateDeclares() {
		World world = new World();
		Candidate figure = world.member(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);

		assertEquals(Optional.of(Gate.PRECEDENCE), CandidateGates.refusal(figure,
				opening(BROKER, seated(figure, MONARCH)), PEOPLES, TABLE),
				"the monarch was offered a junior seat; figures only move up (§7.4)");
		assertEquals(Optional.empty(), CandidateGates.refusal(figure,
				opening(BROKER, seated(figure, DIPLOMAT)), PEOPLES, TABLE),
				"the diplomat is junior to the broker and was refused the promotion");
		assertEquals(Optional.of(Gate.PRECEDENCE), CandidateGates.refusal(figure,
				opening(LASHER, seated(figure, HAMMERER)), PEOPLES, TABLE),
				"the hammerer and the lasher are declared at the same precedence, and a sideways "
						+ "move is not moving up");
	}

	/**
	 * <b>§7.4's trap, asserted rather than trusted.</b> The candidate who passes the precedence gate
	 * is holding an office while doing it. If the gate list ever starts refusing them, it has
	 * quietly become tier 2's "holds no office" pool filter — which is a different rule that happens
	 * to agree today, and the agreement is what this asserts is not being relied on.
	 */
	@Test
	void thePrecedenceGateIsNotTheHoldsNoOfficeFilter() {
		World world = new World();
		Candidate diplomat = world.member(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);

		assertTrue(CandidateGates.admits(diplomat, opening(BROKER, seated(diplomat, DIPLOMAT)),
				PEOPLES, TABLE),
				"the gate list refused a candidate for holding an office. That is tier 2's pool "
						+ "filter (§7.2), it lives in the pool builder, and the two rules agreeing "
						+ "under today's data is exactly what §7.4 says not to lean on");
	}

	/**
	 * <b>Every ordering the shipped table declares, against the number that declares it (V5.2).</b>
	 *
	 * <p>The two fixtures above name their pairs — monarch over broker, diplomat under it, hammerer
	 * beside lasher — which is the producer read once, by hand, on the day they were written. That
	 * covers the rule and not its boundary. The "at" in "at or above" rests entirely on hammerer and
	 * lasher happening to be declared at 40 apiece, and a pack that moved either of them would leave
	 * the equal case tested by nothing while every assertion above went on passing. Coverage that
	 * can lapse without saying so is the same failure the census record has.
	 *
	 * <p>So this walks the table instead of naming pairs out of it, and asserts at the end which
	 * orderings it actually found — a table declaring one rank for everything would satisfy every
	 * case in the loop without exercising the gate at all.
	 *
	 * <p><b>The oracle is the precedence integer, not {@link Office#outranks}.</b> The gate is
	 * written in terms of that method, so an expectation built on it would be the gate agreeing with
	 * itself; the integer is what the office file declares and sits one level below anything the
	 * gate reads it with.
	 */
	@Test
	void everyOrderingTheShippedTableDeclaresIsGatedOnTheDeclaredNumber() {
		World world = new World();
		Candidate figure = world.member(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);

		int promotions = 0;
		int sideways = 0;
		int demotions = 0;

		for (Office held : TABLE.all()) {
			for (Office target : TABLE.all()) {
				// Lower is more senior (§7.4), so the seat is a step up only when the number it
				// declares is strictly below the one the candidate already sits at. Equal is the
				// boundary and it is refused: a sideways move is not moving up.
				boolean movingUp = target.precedence() < held.precedence();

				assertEquals(movingUp ? Optional.empty() : Optional.of(Gate.PRECEDENCE),
						CandidateGates.refusal(figure,
								opening(target.id(), seatedBeside(figure, held.id())),
								PEOPLES, TABLE),
						() -> "the holder of " + held + " was offered " + target + ", which is "
								+ (movingUp ? "a promotion the gate refused"
										: "not moving up and the gate allowed it"));

				if (movingUp) {
					promotions++;
				} else if (target.precedence() == held.precedence()) {
					sideways++;
				} else {
					demotions++;
				}
			}
		}

		assertTrue(promotions > 0,
				"no pair in the shipped table is a promotion, so the gate's passing arm was never "
						+ "reached and this test asserted only that it refuses everybody");
		assertTrue(demotions > 0,
				"no pair in the shipped table is a demotion, so the gate's refusing arm was never "
						+ "reached");

		// Every office is equal to itself, so that many sideways pairs prove nothing; anything
		// above it is two distinct offices declared at one rank, which is the only shape that
		// exercises "at" rather than "above".
		assertTrue(sideways > TABLE.size(),
				() -> "the only equal-precedence pairs in the shipped table are the " + TABLE.size()
						+ " offices against themselves, so no two distinct offices share a rank and "
						+ "the \"at\" in \"at or above\" is carried by nothing. The gate is still "
						+ "right; this suite can no longer show it, and that is the finding");
	}

	/** A seat of an office the pack has since dropped holds no position on precedence (§S3.6.3). */
	@Test
	void aDanglingOfficeRefusesNobody() {
		World world = new World();
		Candidate figure = world.member(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);

		assertEquals(Optional.empty(), CandidateGates.refusal(figure,
				opening(BROKER, seated(figure, dwarfcraft("castellan"))), PEOPLES, TABLE),
				"an office the table cannot resolve is an absence, and an absence is not a rank; "
						+ "treating it as a senior one freezes promotion in any world whose pack "
						+ "dropped an office");
	}

	/**
	 * <b>The by-position requirement is waived unless it is passed, and a declared one that names
	 * nothing admits nobody.</b> The two states are opposite outcomes for the same candidate, which
	 * is why they are two entry points and not a nullable argument (§1.5, §6).
	 */
	@Test
	void theByPositionRequirementIsWaivedUnlessItIsDeclared() {
		World world = new World();
		Candidate diplomat = world.member(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);
		Opening opening = opening(BROKER, seated(diplomat, DIPLOMAT));

		assertEquals(Optional.empty(), CandidateGates.refusal(diplomat, opening, PEOPLES, TABLE),
				"the heir arm and both residue tiers pass no by-position source, and a waived "
						+ "requirement admits");
		assertEquals(Optional.of(Gate.BY_POSITION),
				CandidateGates.refusal(diplomat, opening, PEOPLES, TABLE, Set.of()),
				"an office naming no by-position source admits nobody through the arm, which is "
						+ "DF's behaviour for 24 of its 30 offices (§6)");
		assertEquals(Optional.empty(),
				CandidateGates.refusal(diplomat, opening, PEOPLES, TABLE, Set.of(DIPLOMAT)),
				"the candidate holds the office the source names and was refused anyway");
	}

	/**
	 * <b>A stub is refused rather than passed.</b> The gates below it read a race and a profession a
	 * tombstone does not carry, and "nothing is known about them" is not a qualification.
	 */
	@Test
	void aStrippedRecordIsRefusedAndSaysSo() {
		World world = new World();
		Figure figure = world.mint(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);
		Tombstone stub = Tombstone.of(figure, Optional.empty());

		assertEquals(Optional.of(Gate.STRIPPED_RECORD), CandidateGates.refusal(
				new Candidate(stub, List.of(FigureEntityLink.member(stub.id(), MOUNTAINHOME))),
				opening(BROKER), PEOPLES, TABLE),
				"a stub passed the gate list. It carries no race and no profession, so the child "
						+ "gate and the profession gate were not asked — and were reported as passed");
		assertNotEquals(Optional.of(Gate.STRIPPED_RECORD),
				CandidateGates.refusal(world.member(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED),
						opening(BROKER), PEOPLES, TABLE),
				"the full record is being read as a stub");
	}

	/** A people the scope cannot describe is a loud failure, not a candidate admitted or refused. */
	@Test
	void aPeopleTheScopeCannotDescribeFailsLoudly() {
		World world = new World();
		Candidate figure = world.member(BORN_LONG_AGO, ActorDrafts.UNEXPLAINED);

		IllegalStateException thrown = assertThrows(IllegalStateException.class,
				() -> CandidateGates.refusal(figure, opening(BROKER), Races.EMPTY, TABLE));

		assertTrue(thrown.getMessage().contains("adulthood threshold"), thrown.getMessage());
	}

	/** An opening on an active seat of {@code office}, with no seats standing but that one. */
	private static Opening opening(Identifier office) {
		return opening(office, MOUNTAINHOME, YEAR);
	}

	private static Opening opening(Identifier office, EntityId entity, int year) {
		Seat.Vacant seat = Seat.materialised(entity, office, 0).activated();

		return new Opening(seat, TABLE.get(office).orElseThrow(), List.of(seat), year);
	}

	/** An opening with {@code standing} already seated beside the one being filled. */
	private static Opening opening(Identifier office, Seat standing) {
		Seat.Vacant seat = Seat.materialised(MOUNTAINHOME, office, 0).activated();
		List<Seat> seats = new ArrayList<>(List.of(seat, standing));

		return new Opening(seat, TABLE.get(office).orElseThrow(), seats, YEAR);
	}

	private static Seat seated(Candidate candidate, Identifier office) {
		return Seat.materialised(MOUNTAINHOME, office, 0).activated().install(candidate.id());
	}

	/**
	 * The candidate already sitting in {@code office}, at an index the opening's own vacancy cannot
	 * be: {@link #opening(Identifier, Seat)} materialises the seat being filled at index 0, so an
	 * office walked against itself would otherwise put one seat in the list twice, once vacant and
	 * once held, and the gate would be reading a state the pass cannot produce.
	 */
	private static Seat seatedBeside(Candidate candidate, Identifier office) {
		return Seat.materialised(MOUNTAINHOME, office, 1).activated().install(candidate.id());
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/** The ledger a candidate is minted out of, so that every fixture is somebody the mint made. */
	private static final class World {
		private static final Name NAME = new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("iron"), dwarfcraft("noun"))));

		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger figures;

		private int minted;

		private World() {
			pools.establish(ORIGIN, TestRaces.DWARF, 4096);
			figures = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
					new PooledRegionStorage(pools));
		}

		private Figure mint(int birthYear, Identifier profession) {
			return new ProfessionMint(figures).professionTaken(ORIGIN,
					FigureDraft.living(FigureId.of(REGION, minted++), NAME, TestRaces.DWARF,
							birthYear, profession, Optional.of(ORIGIN), Genome.EMPTY));
		}

		/** Somebody the founding wrote a membership of the mountainhome for. */
		private Candidate member(int birthYear, Identifier profession) {
			return member(birthYear, profession, MOUNTAINHOME);
		}

		private Candidate member(int birthYear, Identifier profession, EntityId entity) {
			Figure figure = mint(birthYear, profession);

			return new Candidate(figure, List.of(FigureEntityLink.member(figure.id(), entity)));
		}

		/** Somebody tied to an entity by whatever link {@code tie} makes of them. */
		private Candidate tied(int birthYear, Function<FigureId, FigureEntityLink> tie) {
			Figure figure = mint(birthYear, ActorDrafts.UNEXPLAINED);

			return new Candidate(figure, List.of(tie.apply(figure.id())));
		}
	}
}
