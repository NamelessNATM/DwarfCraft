package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.vacancy.Holdings;
import com.dwarfcraft.sim.vacancy.MintTier;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * V7.3's done-criterion (§60.5, §7.3, §10.3): tier 3 of the residue cascade — the site is drawn
 * inside the pass, and a site that cannot pay abandons the seat instead of handing the draw to the
 * next one.
 *
 * <h2>Three claims, and the first is the whole reason the tier is shaped this way</h2>
 *
 * <p><b>One draw, no retry.</b> If the drawn settlement holds nobody, the seat is left vacant for
 * this pass and retried next year — <em>even when another settlement of the same entity is standing
 * there full</em>. That is not a simplification of "try the next site": it is what makes the fill a
 * function of one draw rather than of site-list order, because a tier that walked on would let
 * whichever place happens to be enumerated first among the payable ones decide every seat in every
 * world where one settlement has been drained.
 *
 * <p>It is asserted twice, and the second assertion is the one a retry cannot survive. The
 * behavioural half is a two-site entity, one drained and one full, which must answer with nobody
 * some of the time. The arithmetic half is <b>two</b> drained sites, which must cost <b>exactly one
 * draw</b>: a tier that retried would spend a second one reaching the second site, and a tier that
 * looped would spend more — measured against a reference stream rather than against the outcome,
 * because every one of those tiers returns the same empty answer.
 *
 * <p><b>The debit and the mint are one pair.</b> One head leaves the settlement and one name appears,
 * in the same call — "the pool went down by one" is true of the defect as well as of the mechanism
 * (§S3.4, D16), and a headcount drained with nobody to show for it presents as spurious extinction
 * and gets debugged in the dissolution system rather than in this one. The population count is the
 * same scalar and is asserted to agree arithmetically, which is §7.3's word: it is one number with a
 * race tag standing where DF has a vector's index 0.
 *
 * <p><b>And the site is chosen inside the pass by a draw</b>, which is the rework of F3.2's site
 * resolved before the pass was asked. Asserted by running one stream forward over an entity holding
 * two settlements of two different peoples: the strangers come out of both, and each is of the
 * people of the place that paid for them rather than of anything the entity declares.
 *
 * <h2>Why it is driven down a single stream</h2>
 *
 * <p>V4.3's trap, recorded for the fourth time: a legacy source's first value over a pool of two is
 * constant across small seeds, so a seed-varying fixture reports a positional pick as a draw and a
 * draw as positional depending on which way the scramble fell. Every claim about the draw here runs
 * one stream forward instead.
 */
class TheSiteIsOneDrawAndAnUnpayableOneAbandonsTheSeatTest {
	private static final long SEED = 0x7_3005_71EL;

	private static final RegionId REGION = RegionId.of(SEED, 5, -2);

	/** Two settlements of one entity, which is the fixture every no-retry claim needs. */
	private static final SiteId HILLOCK = SiteId.of(REGION, 0);
	private static final SiteId HAMLET = SiteId.of(REGION, 1);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	/** The second entity kind a seat is the same thing to, and what §7.3 being typed on one buys. */
	private static final GovernmentId TOWN_HALL = GovernmentId.of(HILLOCK, 0);

	private static final Identifier BROKER = dwarfcraft("broker");
	private static final Identifier ELF = dwarfcraft("elf");

	private static final Offices TABLE = ShippedOffices.load();

	private static final Races PEOPLES = ShippedRaces.load();

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), PEOPLES);

	/** Well after any founding, so a promotion is not a founding event wearing another name. */
	private static final int YEAR = 240;

	private static final int FOUNDED_TO_HOLD = 90;

	/**
	 * <b>The pair, asserted as a pair.</b> One head leaves and one name appears, in the same call —
	 * and the population count moves with the headcount rather than beside it, which is §7.3's
	 * arithmetic agreement between our one race-tagged scalar and DF's index 0.
	 */
	@Test
	void theDebitAndTheMintAreOneOperation() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.holds(MOUNTAINHOME, HILLOCK);

		int held = world.pools.population(HILLOCK);
		int named = world.figures.size();
		int roster = world.membersOf(MOUNTAINHOME).size();
		int base = world.pools.base(HILLOCK);

		FigureId promoted = world.fill(MOUNTAINHOME, RandomSource.create(SEED)).orElseThrow(
				() -> new AssertionError("a settlement of " + held + " anonymous people could not "
						+ "supply one, so tier 3 is unreachable and the cascade ends at tier 2"));

		assertEquals(held - 1, world.pools.population(HILLOCK),
			"the settlement is not one person lighter. A promotion is a withdrawal (D4) and there is "
					+ "no arm of it that names somebody for free");

		assertEquals(named + 1, world.figures.size(),
			"the world does not hold exactly one more figure. A headcount decremented with nobody to "
					+ "show for it is spurious extinction, and it is debugged in the dissolution "
					+ "system rather than in this one (D16)");

		assertEquals(base, world.pools.base(HILLOCK),
			"the base moved. What a settlement was founded to hold is not what a promotion spends "
					+ "(§59.5)");

		assertEquals(base - world.pools.population(HILLOCK), world.pools.withdrawn(HILLOCK),
			"the headcount and the count of who has been drawn out of it disagree. They are one "
					+ "scalar seen two ways, which is the arithmetic agreement §7.3 records in place "
					+ "of DF's separate index 0");

		assertEquals(roster + 1, world.membersOf(MOUNTAINHOME).size(),
			"the promoted figure is on no roster. A member is on an entity's list through its MEMBER "
					+ "link, and V5.1b established that a minted figure is one of the few people who "
					+ "reliably belongs to anything — an officeholder found only by their incumbency "
					+ "vanishes from the world the day that tenure ends");

		assertTrue(world.membersOf(MOUNTAINHOME).contains(promoted),
			"the membership was written for somebody other than the person who was minted");
	}

	/**
	 * <b>And the stranger is an ordinary adult of the settlement that paid for them</b>, not a
	 * placeholder with a seat: their people, their home and their age all say where they came from.
	 */
	@Test
	void theStrangerIsAnAdultOfTheSettlementThatPaidForThem() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.holds(MOUNTAINHOME, HILLOCK);

		FigureId promoted = world.fill(MOUNTAINHOME, RandomSource.create(SEED)).orElseThrow();

		assertTrue(world.figures.resolve(promoted).isPresent(),
			"the promoted figure resolves to nothing; the tier answered with somebody the ledger has "
					+ "never heard of");

		Figure record = world.figure(promoted);

		assertFalse(record.isDead(), "a seat was filled by somebody minted dead");

		assertEquals(TestRaces.DWARF, record.race(),
			"the stranger is not of the settlement's people. The race is the site's spec and not the "
					+ "entity's (§7.3), and it is also what makes the debit legal — the pool refuses "
					+ "a debit against a people it does not hold");

		assertEquals(Optional.of(HILLOCK), record.homeSite(),
			"the stranger is at home somewhere other than the settlement that paid for them");

		Race dwarves = PEOPLES.get(TestRaces.DWARF).orElseThrow();

		assertTrue(dwarves.isAdult(record.ageIn(YEAR)),
			() -> "a stranger was promoted at " + record.ageIn(YEAR) + ", below dwarven adulthood; "
					+ "the age is drawn across the STANDARD adult band (§7.3)");

		dwarves.lifespan().ifPresent(band -> assertTrue(record.ageIn(YEAR) < band.min(),
			() -> "a stranger was promoted at " + record.ageIn(YEAR) + " against a people whose "
					+ "earliest death by age is " + band.min() + "; they are past their own deadline "
					+ "in the year they are named"));
	}

	/**
	 * <b>The claim: a drawn site that cannot pay abandons the seat.</b> One entity, two settlements,
	 * one of them drained — and the tier answers with nobody a share of the time, <em>while the other
	 * settlement is standing there full</em>. A tier that walked on to the next site would fill this
	 * seat 64 times out of 64.
	 */
	@Test
	void aDrawnSiteThatCannotPayAbandonsTheSeatRatherThanTryingAnother() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.settle(HAMLET, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.drain(HAMLET);
		world.holds(MOUNTAINHOME, HILLOCK, HAMLET);

		RandomSource random = RandomSource.create(SEED);
		int abandoned = 0;
		int filled = 0;

		for (int pass = 0; pass < 64; pass++) {
			if (world.fill(MOUNTAINHOME, random).isPresent()) {
				filled++;
			} else {
				abandoned++;
			}
		}

		assertTrue(abandoned > 0,
			"64 passes over an entity holding one drained settlement and one full one abandoned the "
					+ "seat never. The drained site is drawn and the tier walks on to the one that "
					+ "can pay, which makes the fill a function of site-list order rather than of the "
					+ "draw (§7.3, §10.3)");

		assertTrue(filled > 0,
			"the tier never filled the seat at all, so the abandonments above measure a tier that "
					+ "cannot promote rather than one that declines to retry");

		assertEquals(0, world.pools.population(HAMLET),
			"the drained settlement paid for somebody it does not have");

		for (FigureId promoted : world.membersOf(MOUNTAINHOME)) {
			assertEquals(Optional.of(HILLOCK), world.figure(promoted).homeSite(),
				"a stranger came out of the settlement that holds nobody");
		}
	}

	/**
	 * <b>And the arithmetic half, which a retry cannot survive: two drained sites cost exactly one
	 * draw.</b> Measured against a reference stream rather than against the answer, because a tier
	 * that retried, a tier that looped over every site and a tier that drew once all return the same
	 * empty {@link Optional} here.
	 */
	@Test
	void twoDrainedSitesCostExactlyOneDraw() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.settle(HAMLET, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.drain(HILLOCK);
		world.drain(HAMLET);
		world.holds(MOUNTAINHOME, HILLOCK, HAMLET);

		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.empty(), world.fill(MOUNTAINHOME, spent),
			"two settlements holding nobody supplied a person anyway");

		RandomSource reference = RandomSource.create(SEED);
		reference.nextInt(2);

		assertEquals(reference.nextInt(Integer.MAX_VALUE), spent.nextInt(Integer.MAX_VALUE),
			"the tier did not spend exactly one draw on two drained sites. One draw and no retry is "
					+ "§10.3: a second draw is the next site being tried, and the site-list order it "
					+ "would introduce is invisible in the answer because both sites refuse");
	}

	/** A single site is taken deterministically, which is §10.1's {@code n <= 1} rule in this tier. */
	@Test
	void aSingleSiteSpendsNoDrawOnTheSite() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.drain(HILLOCK);
		world.holds(MOUNTAINHOME, HILLOCK);

		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.empty(), world.fill(MOUNTAINHOME, spent));
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
			"the tier spent a draw choosing between one site. §10.1 is one rule across the heir arm "
					+ "and the tiers, and §11's parity census measures a world where that is every "
					+ "pick");
	}

	/** An entity naming one site twice is one settlement, or the draw is not uniform over places. */
	@Test
	void aSiteNamedTwiceIsOneSettlement() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.drain(HILLOCK);
		world.holds(MOUNTAINHOME, HILLOCK, HILLOCK);

		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.empty(), world.fill(MOUNTAINHOME, spent));
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
			"a site listed twice was drawn between. The draw is uniform over positions, so a "
					+ "duplicate is a settlement counted twice in a pick that is meant to be uniform "
					+ "over places");
	}

	/**
	 * <b>An abandoned seat writes nothing at all.</b> "Nothing happened" and "the pass did not run"
	 * are the pair this project keeps having to tell apart, and this is the first of them (§7.5).
	 */
	@Test
	void anAbandonedSeatWritesNothing() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.drain(HILLOCK);
		world.holds(MOUNTAINHOME, HILLOCK);

		int named = world.figures.size();

		assertEquals(Optional.empty(), world.fill(MOUNTAINHOME, RandomSource.create(SEED)),
			"a settlement holding nobody supplied a person anyway");

		assertEquals(named, world.figures.size(), "a refusal to promote left a figure behind");
		assertEquals(0, world.pools.population(HILLOCK));
		assertEquals(List.of(), world.membersOf(MOUNTAINHOME),
			"a refusal to promote left a membership behind, so the roster names somebody the ledger "
					+ "has no record of");
	}

	/** An entity that holds no settlement at all promotes nobody, and spends nothing finding out. */
	@Test
	void anEntityWithNoSitesFillsNothing() {
		World world = new World();
		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.empty(), world.fill(MOUNTAINHOME, spent),
			"a stranger was minted for an entity that holds nowhere for them to have come from");
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
			"the tier drew over an empty list of sites");
	}

	/**
	 * <b>The site is chosen inside the pass by a draw</b>, which is the rework of F3.2's site
	 * resolved before the pass was asked: one stream forward over two full settlements of two
	 * different peoples puts strangers in both, and each is of the people of the place that paid.
	 */
	@Test
	void theSiteIsDrawnInsideThePassAndTheStrangerIsOfItsPeople() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.settle(HAMLET, ELF, FOUNDED_TO_HOLD);
		world.holds(MOUNTAINHOME, HILLOCK, HAMLET);

		RandomSource random = RandomSource.create(SEED);
		Set<SiteId> paid = new LinkedHashSet<>();

		for (int pass = 0; pass < 64; pass++) {
			FigureId promoted = world.fill(MOUNTAINHOME, random).orElseThrow(
				() -> new AssertionError("a settlement founded to hold " + FOUNDED_TO_HOLD
						+ " could not supply one"));
			Figure record = world.figure(promoted);
			SiteId home = record.homeSite().orElseThrow();

			paid.add(home);

			assertEquals(world.pools.race(home), Optional.of(record.race()),
				"a stranger is not of the people of the settlement that paid for them. The race is "
						+ "read off the site's spec (§7.3), and the entity declares none the tier "
						+ "could have read instead");
		}

		assertEquals(Set.of(HILLOCK, HAMLET), paid,
			"64 passes down one stream drew " + paid.size() + " of the entity's 2 settlements. A "
					+ "tier that always names the same place is F3.2's site resolved before the pass, "
					+ "which is exactly what §7.3 reworks");
	}

	/**
	 * <b>The entity may be a site government, and the id and the membership both follow it.</b> The
	 * cascade is typed on {@link EntityId} because a seat is the same thing to a government as to a
	 * civilization, and V7.3 is what made the figure id derivation agree.
	 */
	@Test
	void aGovernmentSeatMintsIntoTheGovernment() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.holds(TOWN_HALL, HILLOCK);

		FigureId promoted = world.fill(TOWN_HALL, RandomSource.create(SEED)).orElseThrow(
			() -> new AssertionError("a site government could not be supplied out of the settlement "
					+ "it governs"));

		assertEquals(FigureId.ofEntity(TOWN_HALL, 0), promoted,
			"the stranger's id was not derived from the entity whose seat was empty; two entities "
					+ "numbering out of one space hand the same ordinal out twice (§59.6)");

		assertEquals(List.of(promoted), world.membersOf(TOWN_HALL),
			"the membership was written somewhere other than the entity that had the empty seat");

		assertNotEquals(FigureId.ofEntity(MOUNTAINHOME, 0), promoted,
			"a government's people are numbered out of a civilization's space");
	}

	/** Two promotions are two people, because the ordinal is the roster they are about to join. */
	@Test
	void everyPromotionIsANewPerson() {
		World world = new World();
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.holds(MOUNTAINHOME, HILLOCK);

		RandomSource random = RandomSource.create(SEED);
		FigureId first = world.fill(MOUNTAINHOME, random).orElseThrow();
		FigureId second = world.fill(MOUNTAINHOME, random).orElseThrow();

		assertNotEquals(first, second,
			"two seats were filled by the same person. The mint is idempotent per person, so a "
					+ "repeated ordinal is silent: the second seat gets the first stranger and the "
					+ "settlement is charged once (§S3.5)");

		assertEquals(FOUNDED_TO_HOLD - 2, world.pools.population(HILLOCK),
			"the settlement was not charged once per stranger");
	}

	/** A people the scope cannot describe is a loud failure, not a stranger minted on a guess. */
	@Test
	void aPeopleTheScopeCannotDescribeFailsLoudly() {
		World world = new World(Races.EMPTY);
		world.settle(HILLOCK, TestRaces.DWARF, FOUNDED_TO_HOLD);
		world.holds(MOUNTAINHOME, HILLOCK);

		IllegalStateException thrown = assertThrows(IllegalStateException.class,
				() -> world.fill(MOUNTAINHOME, RandomSource.create(SEED)));

		assertTrue(thrown.getMessage().contains("has no entry"), thrown.getMessage());
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/** The seat being filled, as tier 3 is offered it. */
	private static Opening opening(EntityId entity, int year) {
		Seat.Vacant vacancy = Seat.materialised(entity, BROKER, 0).activated();

		return new Opening(vacancy, TABLE.get(BROKER).orElseThrow(), List.of(vacancy), year);
	}

	/**
	 * The pools, the ledger and the history, so that every fixture is a settlement somebody was
	 * really drawn out of.
	 *
	 * <p>It is its own {@link Roster} and its own {@link Holdings}: the roster is derived from the
	 * membership links the tier itself records, the way {@code WorldHistory#rosterOf} derives one, so
	 * a promotion's ordinal is the committed record's and not a counter the fixture keeps.
	 */
	private static final class World implements Roster, Holdings {
		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedgerData records = new FigureLedgerData();
		private final FigureLedger figures;
		private final Chronicle chronicle = Chronicle.inMemory(WorldHistory.EMPTY);
		private final MintTier tier;
		private final List<SiteId> sites = new ArrayList<>();

		private EntityId holder;

		private World() {
			this(PEOPLES);
		}

		private World(Races races) {
			figures = new FigureLedger(records, new TombstoneLedgerData(),
					new PooledRegionStorage(pools));
			tier = new MintTier(chronicle, figures, this, this, pools::population, races,
					TABLES.requireLexicon(), TABLES.requireGrammar());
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
			return entity.equals(holder) ? List.copyOf(sites) : List.of();
		}

		@Override
		public Optional<Identifier> peopleOf(SiteId site) {
			return pools.race(site);
		}

		/**
		 * The full record behind {@code id}. {@link FigureView} carries only what a tombstone can
		 * (§S2.3), and the race and the home site are exactly the two facts §7.3 says come off the
		 * settlement rather than off the entity.
		 */
		private Figure figure(FigureId id) {
			for (Figure figure : records.entries()) {
				if (figure.id().equals(id)) {
					return figure;
				}
			}

			throw new AssertionError("the ledger holds no record of " + id.display());
		}

		private Optional<FigureId> fill(EntityId entity, RandomSource random) {
			return tier.fill(opening(entity, YEAR), random);
		}

		private void settle(SiteId site, Identifier race, int population) {
			pools.establish(site, race, population);
		}

		/** Every anonymous resident gone: a settlement whose whole headcount has been drawn out. */
		private void drain(SiteId site) {
			pools.debit(site, pools.race(site).orElseThrow(), pools.population(site));
		}

		private void holds(EntityId entity, SiteId... held) {
			holder = entity;
			sites.clear();
			sites.addAll(List.of(held));
		}
	}
}
