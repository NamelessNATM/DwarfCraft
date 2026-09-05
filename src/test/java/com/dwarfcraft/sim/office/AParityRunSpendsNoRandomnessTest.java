package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.vacancy.Holdings;
import com.dwarfcraft.sim.vacancy.MintTier;
import com.dwarfcraft.sim.vacancy.WorldgenFill;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * V10.4: <b>draw-count parity</b> (§10, §11) — a pass in which no seat ever has more than one
 * candidate touches the year's stream not at all.
 *
 * <p>§10.1 states the rule three times, once per place it applies: the heir pick, the by-position
 * pick and each tier of the cascade all take a single candidate deterministically, because DF's
 * {@code n <= 1} branch never reaches the generator. Each of those three has its own test and each
 * asserts its own arm — {@code TheHeirPickSpendsNothingOnOneAndFallsThroughOnNone},
 * {@code TheByPositionArmAdmitsNobodyUntilAnOfficeNamesOne},
 * {@code TheRosterPoolIsTheLivingWhoHoldNothing}, {@code TheSiteIsOneDrawAndAnUnpayableOneAbandons}.
 *
 * <p><b>This is the claim none of them makes</b>, and §11 states it as one measurement rather than
 * four: a <em>run</em> over a world of single candidates spends nothing <em>in this pass at all</em>.
 * That is a property of the walk as much as of the arms — the drain, the residue and the resignation
 * recursion each hand a stream down, {@link SuccessionPass} spends none of it itself, and a pass
 * that consulted the generator once to decide an order or break a tie would be invisible to every
 * per-arm assertion above. Here the whole body runs against a real {@link WorldgenFill} over an
 * entity whose every seat has exactly one taker, and the stream comes out where it went in.
 *
 * <h2>Why the stream position rather than a counter</h2>
 *
 * <p>The house idiom: the stream is compared against an untouched one of the same seed after the
 * pass, so a draw spent anywhere inside — in an arm, in a filter, in the body — moves it. A counter
 * would have to be threaded through code that has no reason to know it is being counted, and the
 * thing being asserted is precisely that nothing reached the generator.
 *
 * <p><b>The control is the same run with one extra candidate</b>, and it is what makes the green
 * ones mean anything: a fixture whose arms never ran would pass this test perfectly. So the last
 * test puts a second broker in the pool and requires the stream to have moved.
 *
 * <h2>The mint is the one thing that spends, and it is named rather than avoided</h2>
 *
 * <p>Tier 3 is built over {@link Holdings#none()} here, so it answers with nobody and reaches for
 * nothing. That is not a way around an inconvenient draw: the <em>site</em> pick obeys §10.1 like
 * every other pick and spends nothing on an entity holding one settlement, but the mint that
 * follows draws a name and an age, because a person who did not exist has to be given both
 * ({@link MintTier}). So a world that mints is not a parity world, which is exactly what the
 * succession census shows in a real one — 341 of its fills are mints and each spends four draws,
 * while its 7 single-candidate tier 2 fills spend nothing at all.
 */
class AParityRunSpendsNoRandomnessTest {
	private static final long SEED = 0x0A11_7A_0000_0001L;

	private static final RegionId REGION = RegionId.of(SEED, 3, 5);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);
	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Identifier MONARCH = dwarfcraft("monarch");
	private static final Identifier BROKER = dwarfcraft("broker");
	private static final Identifier HAMMERER = dwarfcraft("hammerer");

	private static final SeatId THE_THRONE = SeatId.of(MOUNTAINHOME, MONARCH, 0);

	private static final Offices TABLE = ShippedOffices.load();

	private static final Races PEOPLES = ShippedRaces.load();

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	/** Above every shipped office's threshold, so no seat is inactive and none is skipped (§8.2). */
	private static final int A_FULL_KINGDOM = 200;

	private static final int BORN_LONG_AGO = 0;
	private static final int YEAR = 200;

	/**
	 * <b>The measurement §11 asks for.</b> Two seats, two arms, one taker each: the throne falls to
	 * the dead king's only eligible child through the heir arm, and the brokerage to the one member
	 * left free through tier 2. Both are filled, and the stream is where it started.
	 *
	 * <p>The order is what makes the second pool a pool of one, and it is the pass's rather than the
	 * fixture's: the drain runs before the residue (§4.3), so the heir is holding the throne by the
	 * time the brokerage asks — and tier 2's filter, which refuses anybody holding an office at all,
	 * erases them from it (§7.2). A fixture that seated them in the other order would be measuring a
	 * pool of two.
	 */
	@Test
	void everySeatWithOneCandidateIsFilledAndTheStreamIsUntouched() {
		World world = new World();
		FigureId king = world.dead();
		FigureId heir = world.member();
		FigureId broker = world.member();

		world.fathered(king, heir);

		RandomSource spent = RandomSource.create(SEED);
		SuccessionPass pass = world.step(List.of(BROKER, MONARCH), spent,
				vacated(MONARCH, 0, king));

		assertEquals(Optional.of(heir), holderOf(pass, MONARCH),
			"the throne went to somebody other than the king's only eligible child; the heir arm "
					+ "did not run and the parity below is being measured over another world");
		assertEquals(Optional.of(broker), holderOf(pass, BROKER),
			"the brokerage went to somebody other than the one member left free; tier 2 did not run");

		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
			spent.nextInt(Integer.MAX_VALUE),
			"the pass spent a draw over a world where every seat had exactly one candidate. That is "
					+ "§10.1's rule in the three places it applies and §10's discipline in the "
					+ "walk between them: a single candidate never reaches the generator, and the "
					+ "body itself spends nothing (§11)");
	}

	/**
	 * <b>And a seat nobody at all can take spends nothing either.</b> Tier 4 is "advance to the next
	 * seat" (§7.5): an empty pool answers with nobody, tier 3 holds no settlement to draw from, and
	 * the seat is left vacant, unparked and unflagged.
	 *
	 * <p>In the same pass as the fills above rather than in a pass of its own, because the number
	 * §11 is about is the run's: a walk that spent a draw discovering that a seat was unfillable
	 * would be spending it in exactly the years a polity has nobody left, which is when the census
	 * has the most seats to offer.
	 */
	@Test
	void aSeatNobodyCanTakeSpendsNothingAndStaysVacant() {
		World world = new World();
		FigureId king = world.dead();
		FigureId heir = world.member();

		world.fathered(king, heir);

		RandomSource spent = RandomSource.create(SEED);
		SuccessionPass pass = world.step(List.of(HAMMERER, BROKER, MONARCH), spent,
				vacated(MONARCH, 0, king));

		assertEquals(Optional.of(heir), holderOf(pass, MONARCH));
		assertEquals(Optional.empty(), holderOf(pass, BROKER),
			"somebody took the brokerage out of a roster whose only free member is on the throne");
		assertEquals(2, pass.stillVacant().size(),
			"the two seats no arm could fill are not both reported vacant; tier 4's outcome is a "
					+ "value and not an absence (§7.5)");

		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
			spent.nextInt(Integer.MAX_VALUE),
			"the pass spent a draw finding out that two seats were unfillable. An empty pool is an "
					+ "answer, and reaching the generator to give it is a draw spent in the years a "
					+ "polity has nobody left (§7.2, §7.5)");
	}

	/**
	 * The control, and what makes the two above worth reading: the identical run with one more
	 * broker on the roster is a pool of two, which is a uniform draw, which moves the stream.
	 *
	 * <p>Without this, a fixture whose arms silently never ran would be green twice over.
	 */
	@Test
	void oneMoreCandidateForOneSeatMovesTheStream() {
		World world = new World();
		FigureId king = world.dead();
		FigureId heir = world.member();

		world.fathered(king, heir);
		world.member();
		world.member();

		RandomSource spent = RandomSource.create(SEED);
		SuccessionPass pass = world.step(List.of(BROKER, MONARCH), spent,
				vacated(MONARCH, 0, king));

		assertTrue(holderOf(pass, BROKER).isPresent(), "the brokerage was not filled at all");

		assertNotEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
			spent.nextInt(Integer.MAX_VALUE),
			"a pool of two was resolved without touching the stream, so the two parity assertions "
					+ "above are measuring a pass whose arms never reached a choice at all");
	}

	// ---- fixtures ----

	private static Optional<FigureId> holderOf(SuccessionPass pass, Identifier office) {
		for (Seat seat : pass.seats()) {
			if (seat.office().equals(office)) {
				return seat.current();
			}
		}

		throw new AssertionError("the pass materialised no seat of " + office);
	}

	/** A seat that fell this year: written empty, and pushed with the holder who left it (§5). */
	private static Departure vacated(Identifier office, int index, FigureId holder) {
		return new Departure(SeatId.of(MOUNTAINHOME, office, index), holder);
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/**
	 * The stores one entity's pass reads: a ledger everybody is minted into, the roster it names,
	 * the descent links the heir arm walks, and the real cascade over them.
	 *
	 * <p>Tier 3 is real and is built over {@link Holdings#none()} — an entity holding no settlement,
	 * which is what makes it answer with nobody without reaching for a name (see the class note).
	 */
	private final class World implements Roster, Candidates, Lineage {
		private static final Name NAME = new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("iron"), dwarfcraft("noun"))));

		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger figures;
		private final Map<FigureId, Candidate> known = new HashMap<>();
		private final Map<FigureId, List<FigureId>> children = new HashMap<>();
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

		@Override
		public List<FigureId> childrenOf(FigureId parent) {
			return children.getOrDefault(parent, List.of());
		}

		/** One pass over this entity, through the production arms, on {@code random}. */
		private SuccessionPass step(List<Identifier> positions, RandomSource random,
				Departure... queue) {
			MintTier tier3 = new MintTier(Chronicle.inMemory(WorldHistory.EMPTY), figures, this,
					Holdings.none(), site -> 0, PEOPLES, TABLES.requireLexicon(),
					TABLES.requireGrammar());

			return SuccessionPass.of(
					new Polity(MOUNTAINHOME, YEAR, positions, List.of(), A_FULL_KINGDOM, Set.of(),
							List.of(queue)),
					TABLE, figures::resolve,
					new WorldgenFill(TABLE, this, this, PEOPLES, this, tier3, random));
		}

		/** Somebody on the roster with nothing any filter has to say about them. */
		private FigureId member() {
			return remember(mint(BORN_LONG_AGO, false));
		}

		/** The holder a seat was vacated by: on the roster, and no longer alive. */
		private FigureId dead() {
			return remember(mint(BORN_LONG_AGO, true));
		}

		private void fathered(FigureId parent, FigureId child) {
			children.computeIfAbsent(parent, whose -> new ArrayList<>()).add(child);
		}

		private FigureId remember(Figure figure) {
			known.put(figure.id(), new Candidate(figure,
					List.of(FigureEntityLink.member(figure.id(), MOUNTAINHOME))));
			roster.add(figure.id());
			return figure.id();
		}

		private Figure mint(int birthYear, boolean buried) {
			FigureDraft draft = FigureDraft.living(next(), NAME, TestRaces.DWARF, birthYear,
					ActorDrafts.UNEXPLAINED, Optional.of(ORIGIN), Genome.EMPTY);

			return new ProfessionMint(figures).professionTaken(ORIGIN,
					buried ? draft.died(YEAR - 1, dwarfcraft("old_age")) : draft);
		}

		private FigureId next() {
			return FigureId.of(REGION, minted++);
		}
	}
}
