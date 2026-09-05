package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.FigureView;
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

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * V7.4's done-criterion (§60.5, §7.5): tier 4 of the residue cascade — the seat nobody could take is
 * left exactly as it stood, and next year's pass walks it again.
 *
 * <h2>Asserting that nothing happened, honestly</h2>
 *
 * <p>An absence is the hardest claim to write, because a test that checks the four fields the author
 * thought of is green over the fifth. Two things are done about that here.
 *
 * <p><b>It is asserted against a producer rather than against a fixture.</b> The cascade under test
 * is {@link WorldgenFill} — tier 2 over a real roster, tier 3 over a real settlement — driven by the
 * real {@link SuccessionPass}, in a world whose settlement has been drained and whose roster holds
 * nobody who qualifies. A {@link SeatFill#NOBODY} bound to the same pass would produce the same
 * empty year while proving nothing, because the tiers would never have run.
 *
 * <p><b>And the comparison is of whole records rather than of chosen fields.</b> The entity is
 * compared as a {@link Polity} — seats, queue, superseded offices and all — and the world is
 * compared as its four stores encoded whole. An incumbency, a figure, a tombstone, a debit, a
 * membership link or a flag on the seat all fail it, and so does the field this test does not know
 * about, which is the point of encoding the stores instead of reading them.
 *
 * <h2>The contrast with DF is deliberate</h2>
 *
 * <p>DF's live-play office router parks a failure in a candidate list and comes back to it. The
 * worldgen pass does not: §7.5 is "advance to the next seat", and there is no parking structure, no
 * flag and no retry counter to be found. Which makes the retry a property of the seat record rather
 * than of anything the pass remembers — the seat is still vacant and still active, so Pass B scans
 * it again — and that is what the second test measures by letting the settlement refill.
 */
class AnUnfillableSeatWritesNothingAndIsRetriedTest {
	private static final long SEED = 0x7_4000_71EL;

	private static final RegionId REGION = RegionId.of(SEED, 5, -2);

	/** The entity's one settlement, and what tier 3 draws. */
	private static final SiteId HILLOCK = SiteId.of(REGION, 0);

	/** Somewhere else entirely: where the fixture's roster members were drawn from, years ago. */
	private static final SiteId ORIGIN = SiteId.of(REGION, 1);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Identifier BROKER = dwarfcraft("broker");

	private static final Offices TABLE = ShippedOffices.load();

	private static final Races PEOPLES = ShippedRaces.load();

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), PEOPLES);

	/** Well after any founding, so an empty year is a polity's ordinary state rather than its first. */
	private static final int YEAR = 240;

	/** Comfortably over the broker's threshold, so the seat is active and the residue visits it. */
	private static final int POPULATION = 90;

	private static final int BORN_LONG_AGO = YEAR - 60;

	/**
	 * <b>The whole claim.</b> Tier 2 finds nobody free, tier 3 draws a settlement that cannot pay,
	 * tier 4 does nothing — and the entity and the world are the same records afterwards that they
	 * were before.
	 */
	@Test
	void anUnfillableSeatLeavesTheEntityAndTheWorldExactlyAsTheyWere() {
		World world = drainedWorld();
		Polity standing = world.materialise();

		String before = world.snapshot();

		SuccessionPass pass = world.step(standing, RandomSource.create(SEED));

		assertEquals(List.of(), pass.fills(),
			"a world whose roster holds one corpse and one child and whose only settlement holds "
					+ "nobody seated somebody anyway");

		assertEquals(standing, standing.after(pass, YEAR, POPULATION),
			"the entity is not the record it was. Tier 4 is 'advance to the next seat' (§7.5) — no "
					+ "parking, no flag, no retry counter and no queue entry — so a pass in which "
					+ "every tier declined has nothing to store back");

		assertEquals(before, world.snapshot(),
			"the world was written to by a pass that filled nothing. An unfillable seat produces no "
					+ "incumbency, no figure, no tombstone, no debit and no membership link, and the "
					+ "stores are compared whole so that the write this test did not think of fails "
					+ "it too");

		assertEquals(List.of(), pass.queue(),
			"the seat was parked. DF's live-play router keeps a candidate list and the worldgen pass "
					+ "does not (§7.5); a queue entry here is a vacancy resolved twice next year");

		assertEquals(List.of(seat(standing).id()), pass.stillVacant().stream().map(Seat::id).toList(),
			"the seat the cascade declined is not reported vacant, so a caller counting empty seats "
					+ "would see a filled world");
	}

	/**
	 * <b>And the seat is retried the following year</b>, out of the same seat record rather than out
	 * of anything the failed pass remembered: the settlement is credited a resident back, the next
	 * year's pass walks the same vacancy, and tier 3 pays.
	 */
	@Test
	void theSameSeatIsWalkedAgainTheFollowingYear() {
		World world = drainedWorld();
		Polity standing = world.materialise();

		SuccessionPass declined = world.step(standing, RandomSource.create(SEED));
		Polity carried = standing.after(declined, YEAR + 1, POPULATION);

		world.credit(HILLOCK, 1);

		SuccessionPass filled = world.step(carried, RandomSource.create(SEED));

		assertEquals(1, filled.fills().size(),
			"the year after a settlement was credited a resident back, the seat that was left vacant "
					+ "was not filled. Nothing parked it and nothing flagged it, so it is a vacancy "
					+ "again in every year it stays empty (§7.5)");

		SuccessionPass.Fill fill = filled.fills().getFirst();

		assertEquals(SuccessionPass.Route.CASCADE, fill.route(),
			"the seat was filled by the drain, which means the failed pass left a queue entry behind");

		assertEquals(seat(standing).id(), fill.seat().id(),
			"a different seat was filled. The retry is the same seat record walked again, not a "
					+ "second one materialised because the first went unfilled");

		assertEquals(Optional.of(HILLOCK), world.figure(fill.figure()).homeSite(),
			"the seat was filled by somebody other than the stranger the settlement paid for, so "
					+ "tier 2 answered where the fixture expects tier 3 to");

		assertEquals(0, world.pools.population(HILLOCK),
			"the credited resident is still anonymous, so the fill above was not a promotion");
	}

	/**
	 * <b>A pass in which every tier declines consumes no randomness at all</b>, which is §11's
	 * parity census in miniature: an empty pool is taken without a draw, a single site is taken
	 * without a draw, and tier 4 is not a roll.
	 */
	@Test
	void aPassWhereEveryTierDeclinesSpendsNothing() {
		World world = drainedWorld();
		Polity standing = world.materialise();

		RandomSource spent = RandomSource.create(SEED);

		world.step(standing, spent);

		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
			"the pass spent a draw on a year in which nobody was chosen. §10.1 is one rule across "
					+ "the arms and the tiers, and a draw spent reaching an empty answer moves every "
					+ "later seat's draw in the pass without changing any count");
	}

	/**
	 * The fixture's own gate, and the absence's: the tiers decline above because the world has
	 * nobody, not because the cascade was never reached — and the entity record and the store
	 * snapshot that the first test asserts are unchanged both move when somebody is seated. An
	 * absence asserted with no exercise of what replaces it is green in exactly the broken world it
	 * was written to rule out.
	 */
	@Test
	void theSameFixtureWithAPayableSettlementFillsTheSeat() {
		World world = drainedWorld();
		Polity standing = world.materialise();

		world.credit(HILLOCK, POPULATION);

		String before = world.snapshot();
		SuccessionPass pass = world.step(standing, RandomSource.create(SEED));

		assertEquals(1, pass.fills().size(),
			"the cascade filled nothing over a settlement holding " + POPULATION + " anonymous "
					+ "people, so every measurement above is of a seat the residue never visited "
					+ "rather than of a cascade that declined");

		assertNotEquals(standing, standing.after(pass, YEAR, POPULATION),
			"a filled seat left the entity unchanged, so the comparison the first test makes cannot "
					+ "tell a fill from a refusal");

		assertNotEquals(before, world.snapshot(),
			"a filled seat left all four stores unchanged, so the snapshot the first test compares "
					+ "is blind to the figure, the debit and the membership link a fill writes — "
					+ "which would make the absence it asserts trivially true");
	}

	/** The one seat of the one office, as the entity carries it. */
	private static Seat seat(Polity polity) {
		return polity.seats().getFirst();
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/**
	 * A polity with one seat, one drained settlement, and a roster of two people who cannot take it:
	 * somebody who died last year and somebody who is not old enough.
	 *
	 * <p>Both are on the roster on purpose. An entity with no members at all declines at tier 2 by
	 * having nothing to filter, and this test would then be measuring an empty list rather than a
	 * pool builder that ran and rejected everybody.
	 */
	private static World drainedWorld() {
		World world = new World();

		world.settle(HILLOCK, POPULATION);
		world.drain(HILLOCK);
		world.holds(HILLOCK);
		world.dead();
		world.child();

		return world;
	}

	/**
	 * The pools, the ledger, the history and the seats, so that every fixture is somebody the world
	 * really minted and every settlement is one somebody was really drawn out of.
	 *
	 * <p>It is its own {@link Roster}, {@link Holdings}, {@link Candidates} and
	 * {@link SuccessionPass.Figures}: each is derived from the committed record — the membership
	 * links the chronicle holds, the pools the ledger debits — rather than from a list the fixture
	 * keeps beside them, so a write the tiers make is a write these answers with.
	 */
	private static final class World implements Roster, Holdings, Candidates,
			SuccessionPass.Figures {
		private static final Name NAME = new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("iron"), dwarfcraft("noun"))));

		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedgerData records = new FigureLedgerData();
		private final TombstoneLedgerData tombstones = new TombstoneLedgerData();
		private final FigureLedger figures;
		private final Chronicle chronicle = Chronicle.inMemory(WorldHistory.EMPTY);
		private final MintTier mint;
		private final List<SiteId> sites = new ArrayList<>();

		private World() {
			figures = new FigureLedger(records, tombstones, new PooledRegionStorage(pools));
			mint = new MintTier(chronicle, figures, this, this, pools::population, PEOPLES,
					TABLES.requireLexicon(), TABLES.requireGrammar());

			pools.establish(ORIGIN, TestRaces.DWARF, 4096);
		}

		@Override
		public List<FigureId> membersOf(EntityId entity) {
			List<FigureId> roster = new ArrayList<>();

			for (FigureEntityLink link : chronicle.state().links()) {
				if (link.kind().rosters() && link.entity().equals(entity)) {
					roster.add(link.figure());
				}
			}

			return List.copyOf(roster);
		}

		@Override
		public List<SiteId> of(EntityId entity) {
			return entity.equals(MOUNTAINHOME) ? List.copyOf(sites) : List.of();
		}

		@Override
		public Optional<Identifier> peopleOf(SiteId site) {
			return pools.race(site);
		}

		@Override
		public Optional<Candidate> at(FigureId figure) {
			return figures.resolve(figure)
					.map(record -> new Candidate(record, chronicle.state().linksOf(figure)));
		}

		@Override
		public Optional<FigureView> resolve(FigureId figure) {
			return figures.resolve(figure);
		}

		/**
		 * The whole of what this world stores, encoded. Four stores rather than the fields this test
		 * would have thought to read, because the write it did not think of is the one an absence
		 * test misses.
		 */
		private String snapshot() {
			return String.join("\n",
					encode(WorldHistory.CODEC, chronicle.state()),
					encode(FigureLedgerData.CODEC, records),
					encode(TombstoneLedgerData.CODEC, tombstones),
					encode(PopulationPoolData.CODEC, pools));
		}

		private static <T> String encode(Codec<T> codec, T value) {
			return codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow().toString();
		}

		/**
		 * The entity as a year of the pass leaves it: the seat is Pass B's own record, materialised
		 * and activated by the production path rather than assembled here.
		 */
		private Polity materialise() {
			Polity fresh = Polity.of(MOUNTAINHOME, YEAR, List.of(BROKER), POPULATION);

			return fresh.after(step(fresh, RandomSource.create(SEED)), YEAR, POPULATION);
		}

		private SuccessionPass step(Polity polity, RandomSource random) {
			return SuccessionPass.of(polity, TABLE, this, new WorldgenFill(TABLE, this,
					Lineage.none(), PEOPLES, this, mint, random));
		}

		private void settle(SiteId site, int anonymous) {
			pools.establish(site, TestRaces.DWARF, anonymous);
		}

		/**
		 * Every anonymous resident drawn out and named over the centuries: a settlement that still
		 * holds its people and has nobody left for tier 3 to promote.
		 */
		private void drain(SiteId site) {
			pools.debit(site, pools.race(site).orElseThrow(), pools.population(site));
		}

		private void credit(SiteId site, int residents) {
			pools.credit(site, TestRaces.DWARF, residents);
		}

		private void holds(SiteId... held) {
			sites.clear();
			sites.addAll(List.of(held));
		}

		/** Somebody the roster names who died last year: alive is the pool's first filter. */
		private FigureId dead() {
			return member(FigureDraft.living(next(), NAME, TestRaces.DWARF, BORN_LONG_AGO,
					ActorDrafts.UNEXPLAINED, Optional.of(ORIGIN), Genome.EMPTY)
					.died(YEAR - 1, dwarfcraft("old_age")));
		}

		/** Somebody the roster names who is not old enough by their own people's reckoning. */
		private FigureId child() {
			// Born the year before the pass runs, rather than one year short of adulthood: the
			// retry below steps the same world a year on, and a candidate who comes of age between
			// the two passes would fill the seat off the roster and measure tier 2.
			return member(FigureDraft.living(next(), NAME, TestRaces.DWARF, YEAR - 1,
					ActorDrafts.UNEXPLAINED, Optional.of(ORIGIN), Genome.EMPTY));
		}

		private FigureId member(FigureDraft draft) {
			Figure figure = new ProfessionMint(figures).professionTaken(ORIGIN, draft);

			chronicle.record(FigureEntityLink.member(figure.id(), MOUNTAINHOME));

			return figure.id();
		}

		/** The full record behind {@code id}, which carries the home site a stub would not. */
		private Figure figure(FigureId id) {
			for (Figure figure : records.entries()) {
				if (figure.id().equals(id)) {
					return figure;
				}
			}

			throw new AssertionError("the ledger holds no record of " + id.display());
		}

		/** The next place in the entity's own sequence, which is where tier 3 takes its ids from. */
		private FigureId next() {
			return FigureId.ofEntity(MOUNTAINHOME, membersOf(MOUNTAINHOME).size());
		}
	}
}
