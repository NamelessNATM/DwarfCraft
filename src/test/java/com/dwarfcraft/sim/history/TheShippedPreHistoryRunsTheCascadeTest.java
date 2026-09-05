package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.LedgerBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.office.Seat;
import com.dwarfcraft.sim.office.SeatBookData;
import com.dwarfcraft.sim.office.ShippedOffices;
import com.dwarfcraft.sim.office.Succession;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.site.SiteHoldings;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.worklist.WorkListScope;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * V7.5: the world tier's pre-history steps its civilizations' offices, and the seats it cannot fill
 * from a roster are filled out of a settlement (§60.2, §7, §11).
 *
 * <p><b>Not a test of any arm — every one of them has its own — but of the thing none of them could
 * have.</b> V6.1 built the declared rule, V7.2 tier 2, V7.3 tier 3 and V7.4 the absence that is tier
 * 4, and all four were unreachable from a world anybody could play: every scope in the tree
 * inherited {@link Succession#none()}, so the per-civ step asked whether the scope held any offices,
 * was told no, and returned. This runs the shipped machine — {@link AnnualCycle#machine()} over
 * {@link PreHistory#run} — over the world scope a founded world actually builds, and asserts the
 * cascade left its marks on the stores.
 *
 * <p><b>The control is the same run with no succession</b>, which is the shape V7.4 established for
 * asserting an absence: a world that fills nothing has to be told apart from a machine that did not
 * run, and the only way to do that is to run both and require the numbers to move.
 */
class TheShippedPreHistoryRunsTheCascadeTest {
	private static final long SEED = 0x5EED_0F_5EA75L;

	/** Long enough for Pass B to materialise, the cascade to fill, and the fills to be stepped again. */
	private static final int YEARS = 40;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	/**
	 * <b>The seats exist, they are held, and the people in them are not the founders alone.</b> One
	 * office per roster is filled at the founding (§S3.1); every other seat in every civilization is
	 * a vacancy this pass is the first thing in the tree ever to walk.
	 */
	@Test
	void thePreHistorySeatsTheOfficesItsCivilizationsDeclare() {
		World world = World.founded();
		world.run(new CivSuccession(world.chronicle, world.seats, ShippedCivTemplates.load(),
				ShippedOffices.load(), world.ledger, Relations.none(), ShippedRaces.load(),
				world.holdings(), world.pools::population, TABLES.requireLexicon(),
				TABLES.requireGrammar()));

		assertNotEquals(0, world.seats.size(),
			"no entity has a seat after " + YEARS + " years; Pass B never ran, which means the "
					+ "per-civ step never found a succession to step (§4.2)");

		int held = 0;
		int seats = 0;

		for (SeatBookData.Standing standing : world.seats.entries()) {
			for (Seat seat : standing.seats()) {
				seats++;
				held += seat instanceof Seat.Held ? 1 : 0;
			}
		}

		assertNotEquals(0, seats, "the seats were stored empty");
		assertTrue(held > world.civilizations(),
			"only " + held + " of " + seats + " seats are held across " + world.civilizations()
					+ " civilizations, which is no more than the thrones the founding already "
					+ "filled; the drain and the residue walked and filled nothing (§4.3, §7)");
	}

	/**
	 * <b>Tier 3's marks, as a set rather than one at a time.</b> A stranger is a name that did not
	 * exist, a settlement one person lighter, and a membership link — in one operation (§S3.4, D16),
	 * so a run that produced two of the three is the defect this asserts against rather than a
	 * partial success.
	 */
	@Test
	void theSeatsNobodyOnARosterCanTakeAreFilledOutOfASettlement() {
		World world = World.founded();

		int named = world.ledger.size();
		int members = world.members();
		int living = world.headcount();

		world.run(new CivSuccession(world.chronicle, world.seats, ShippedCivTemplates.load(),
				ShippedOffices.load(), world.ledger, Relations.none(), ShippedRaces.load(),
				world.holdings(), world.pools::population, TABLES.requireLexicon(),
				TABLES.requireGrammar()));

		int minted = world.ledger.size() - named;

		assertNotEquals(0, minted,
			"the pass named nobody. Every civilization declares more offices than it has living "
					+ "members to seat, so tier 3 is the only arm that can answer the rest (§7.3)");

		assertEquals(minted, world.members() - members,
			"a promoted stranger was minted with no membership link. A figure that belongs to "
					+ "nothing is invisible to the roster, to dissolution and to the ageing pass, "
					+ "and would vanish from the world that named them the day their tenure ended "
					+ "(§7.3, V5.1b)");

		assertEquals(minted, living - world.headcount(),
			"the settlements are not exactly as many people lighter as the world is heavier. A "
					+ "promotion is a withdrawal and there is no arm of it that names somebody for "
					+ "free (D4, D16)");
	}

	/**
	 * The control (V7.4's shape). The identical world and the identical machine, with the scope
	 * declaring no succession: no seat, no stranger, no debit. What this rules out is a green pair
	 * of tests above measuring something the founding did.
	 */
	@Test
	void theSameYearsOverAScopeWithNoSuccessionWriteNothing() {
		World world = World.founded();

		int named = world.ledger.size();
		int living = world.headcount();

		world.run(Succession.none());

		assertEquals(0, world.seats.size(), "a scope that steps no offices materialised seats");
		assertEquals(named, world.ledger.size(), "a scope that steps no offices named somebody");
		assertEquals(living, world.headcount(), "a scope that steps no offices drained a settlement");
	}

	// ---- fixtures ----

	/** A founded world's stores, and the shipped machine over the scope built from them. */
	private static final class World {
		private final CivFounding.Roster roster;
		private final Chronicle chronicle;
		private final FigureLedger ledger;
		private final PopulationPoolData pools;
		private final com.dwarfcraft.sim.site.SiteData sites;
		private final SeatBookData seats = new SeatBookData();

		private World(CivFounding.Roster roster, FoundingCommit commit) {
			this.roster = roster;
			this.chronicle = commit.chronicle();
			this.ledger = commit.ledger();
			this.pools = commit.pools();
			this.sites = commit.sites();
		}

		static World founded() {
			CivFounding.Roster placed = place();
			assertFalse(placed.founded().isEmpty(), "the founding seated nobody; nothing is measured");
			return new World(placed, FoundingCommit.of(placed));
		}

		/** The production world scope, run for {@link #YEARS} years by the production loop. */
		void run(Succession succession) {
			WorkListScope scope = PreHistory.worldScope(chronicle, ActorRoster.EMPTY,
					new LedgerBook(() -> chronicle.state().everyRosterFigure(), ledger),
					ShippedRaces.load(), succession);

			try (RandomScope stream = RandomScope.root(SEED, scope.name())) {
				PreHistory.run(AnnualCycle.machine(), scope, WorldAge.clamping(YEARS), stream);
			}
		}

		SiteHoldings holdings() {
			return new SiteHoldings(sites, pools);
		}

		int civilizations() {
			return roster.size();
		}

		/** Everybody still anonymous, across every settlement the founding secured. */
		int headcount() {
			int living = 0;

			for (CivFounder.Founding founding : roster.founded()) {
				living += pools.population(founding.site().id());
			}

			return living;
		}

		/** How many rostered memberships the world holds, across every civilization. */
		int members() {
			int members = 0;
			Set<CivId> civilizations = new HashSet<>();

			for (CivFounder.Founding founding : roster.founded()) {
				civilizations.add(founding.civilization().id());
			}

			for (CivId civ : civilizations) {
				members += chronicle.state().rosterOf(civ).size();
			}

			return members;
		}
	}

	private static CivFounding.Roster place() {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES,
					ShippedCivTemplates.load(), ShippedRegistries.values(), extent(4),
					RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream).placement();
		}
	}

	/** A square civilized world, every region inside it civilized. */
	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}
}
