package com.dwarfcraft.sim.vacancy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.LedgerBook;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.CivFounder;
import com.dwarfcraft.sim.history.CivFounding;
import com.dwarfcraft.sim.history.FoundingCommit;
import com.dwarfcraft.sim.history.Incumbency;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * F3.2: a seat nobody can fill is filled out of the anonymous layer, and the withdrawal and the name
 * are one operation (§59.6, D4).
 *
 * <p>This is the mechanism §D4 calls the world's continuous supply of unrelated people. The founder
 * cohort injects ten strangers once; by generation 3 those ten are one lineage and a correct incest
 * filter rejects every pair in the settlement — <b>the gate is working and the pool is empty</b>.
 * What refills it is this: ninety anonymous residents the founding never touched, drawn on one at a
 * time as offices fall empty and nobody already named can take them.
 *
 * <p>The assertions below fail on different implementations of the same feature. Promoting when a
 * member could have taken the seat spends a stranger the world will want later; promoting out of a
 * settlement that holds nobody either throws at the debit or invents a person; and a decrement with
 * no named figure behind it is D16's spurious extinction, which presents as a dissolution bug in a
 * system that has nothing to do with this one.
 */
class AVacancyPromotesFromTheHeadcountTest {
	private static final long SEED = 0x3F2_0000L;

	/** Well after the founding, so a promotion is not a founding event wearing another name. */
	private static final int YEAR = 50;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Races PEOPLES = ShippedRaces.load();

	/**
	 * <b>The pair, and it is asserted as a pair.</b> One name appears and one head leaves, in the
	 * same call — "the pool went down by one" is true of the defect as well as of the mechanism
	 * (§S3.4, D16).
	 *
	 * <p>The world it runs in is one whose founders are dead and whose one officeholder is not: the
	 * ordinary state of a civilization fifty years in, and the state that makes the fallback the only
	 * arm that can run.
	 */
	@Test
	void aPromotionTakesOneHeadAndGivesOneName() {
		World world = World.founded();
		world.buryTheCohort();

		SiteId site = world.site();
		int held = world.pools.population(site);
		int named = world.ledger.size();
		int roster = world.state().rosterOf(world.civ()).size();

		VacancyPass.Filled filled = world.fill(world.vacantOffice()).orElseThrow(
				() -> new AssertionError("a settlement of " + held + " anonymous people could not "
						+ "supply one, so the fallback §59.6 calls terminal is unreachable"));

		assertTrue(filled.promoted(),
			"a seat was filled without a promotion in a civilization whose only living member "
					+ "already holds an office; the candidate arm is qualifying somebody it should "
					+ "not");

		assertEquals(held - 1, world.pools.population(site),
			"the settlement is not one person lighter. A promotion is a withdrawal (D4) and there is "
					+ "no arm of it that names somebody for free");

		assertEquals(named + 1, world.ledger.size(),
			"the world does not hold exactly one more figure. A headcount decremented with nobody to "
					+ "show for it is spurious extinction, and it is debugged in the dissolution "
					+ "system rather than in this one (D16)");

		assertEquals(roster + 1, world.state().rosterOf(world.civ()).size(),
			"the promoted figure is on no roster. A member is on an entity's list through its MEMBER "
					+ "link (§59.7); an officeholder found only by their incumbency vanishes from "
					+ "the world the day that tenure ends");

		assertEquals(world.pools.base(site) - world.pools.population(site),
				world.pools.withdrawn(site),
			"the base moved. Promotion is the one writer allowed to move a base and this is not that "
					+ "promotion (§59.5)");
	}

	/**
	 * <b>And the promoted stranger is an ordinary person of that settlement</b>, not a placeholder
	 * with a seat: their people, their home and their age all say they came out of the pool that paid
	 * for them.
	 */
	@Test
	void thePromotedStrangerIsAnAdultOfTheSettlementTheyCameOutOf() {
		World world = World.founded();
		world.buryTheCohort();

		FigureId promoted = world.fill(world.vacantOffice()).orElseThrow().holder();
		FigureView record = world.ledger.resolve(promoted).orElseThrow(
			() -> new AssertionError("the promoted figure resolves to nothing; the incumbency names "
					+ "somebody the ledger has never heard of"));

		assertFalse(record.isDead(), "a seat was filled by somebody minted dead");

		Race people = world.people();

		assertTrue(people.isAdult(record.ageIn(YEAR)),
			() -> "a stranger was promoted at " + record.ageIn(YEAR) + ", below " + people.id()
					+ "'s adulthood; a promotion draws in the STANDARD adult band (§59.7)");

		people.lifespan().ifPresent(band -> assertTrue(record.ageIn(YEAR) < band.min(),
			() -> "a stranger was promoted at " + record.ageIn(YEAR) + " against a people whose "
					+ "earliest death by age is " + band.min() + "; they are past their own deadline "
					+ "in the year they are named"));

		assertEquals(world.state().holderOf(world.civ(), world.vacantOffice(), YEAR)
				.map(Incumbency::holder), Optional.of(promoted),
			"the seat the promotion was made for is still empty afterwards");
	}

	/**
	 * <b>A member who qualifies is seated and no stranger is spent.</b> The promotion arm is the
	 * fallback and not the first answer: a world that promoted whenever a seat fell empty would drain
	 * a settlement of ninety in as many vacancies, and would do it while ten perfectly good citizens
	 * stood in it.
	 */
	@Test
	void aQualifyingMemberIsSeatedAndTheHeadcountDoesNotMove() {
		World world = World.founded();

		int held = world.pools.population(world.site());
		int named = world.ledger.size();

		VacancyPass.Filled filled = world.fill(world.vacantOffice()).orElseThrow(
				() -> new AssertionError("a civilization of ten living founders qualified nobody"));

		assertFalse(filled.promoted(), "a stranger was promoted past nine idle living founders");

		assertTrue(world.cohortIds().contains(filled.holder()),
			"the seat went to somebody who is not one of the civilization's own people");

		assertEquals(held, world.pools.population(world.site()),
			"the settlement paid for a seat that was filled from the roster");
		assertEquals(named, world.ledger.size(),
			"a figure was minted for a seat that was filled from the roster");
	}

	/**
	 * <b>A settlement that holds nobody promotes nobody, and the seat stays vacant.</b> Asked
	 * <em>before</em> the mint rather than discovered inside it: an exhausted pool is an ordinary
	 * outcome of the sim, and a thrown debit would turn it into a defect report about accounting
	 * (§S3.4, {@link com.dwarfcraft.sim.quota.ActorDrafts}).
	 */
	@Test
	void aDrainedSettlementFillsNothingAndWritesNothing() {
		World world = World.founded();
		world.buryTheCohort();
		world.drain();

		int named = world.ledger.size();
		Identifier office = world.vacantOffice();

		assertEquals(Optional.empty(), world.fill(office),
			"a settlement holding nobody supplied a person anyway");

		assertEquals(named, world.ledger.size(), "a refusal to promote left a figure behind");
		assertEquals(0, world.pools.population(world.site()));
		assertEquals(Optional.empty(), world.state().holderOf(world.civ(), office, YEAR),
			"a seat nobody could fill was recorded as filled. An office with no incumbent is the "
					+ "absence of a record (§S3.2), and that is a legal state of the world");
	}

	/**
	 * <b>Two promotions are two people, and neither is one of the founders.</b> The ordinal is the
	 * size of the roster they are about to join, so the founding cohort's numbers and every promotion
	 * after it are one gap-free sequence — an id handed out twice would silently hand the second
	 * vacancy the first stranger, through a mint that is idempotent per person and would report
	 * nothing at all (§S3.5).
	 */
	@Test
	void everyPromotionIsANewPersonAndNoneOfThemIsAFounder() {
		World world = World.founded();
		world.buryTheCohort();

		List<Identifier> offices = world.offices();
		FigureId first = world.fill(offices.get(0)).orElseThrow().holder();
		FigureId second = world.fill(offices.get(1)).orElseThrow().holder();

		assertNotEquals(first, second,
			"two vacancies were filled by the same person. The mint is idempotent per person, so a "
					+ "repeated ordinal is silent: the second seat gets the first stranger and the "
					+ "settlement is charged once");

		Set<FigureId> founders = world.cohortIds();

		assertFalse(founders.contains(first), "a promotion re-used a founder's id");
		assertFalse(founders.contains(second), "a promotion re-used a founder's id");

		assertEquals(2, world.pools.base(world.site()) - world.pools.population(world.site())
				- CivFounder.FOUNDING_ROSTER,
			"the settlement is not short exactly the ten it was founded short plus the two it has "
					+ "been promoted out of since");
	}

	/**
	 * <b>A seat with a holder is not a vacancy.</b> Loudly, because the alternative is a second
	 * incumbency on one office — which {@link WorldHistory} refuses at its own writer, one layer too
	 * late to say which pass thought the seat was empty.
	 */
	@Test
	void aHeldSeatIsRefused() {
		World world = World.founded();
		Identifier throne = world.throne();

		assertThrows(IllegalStateException.class, () -> world.fill(throne),
			"the pass filled an office the founding ruler is sitting in");
	}

	// ---- fixtures ----

	/** One founded civilization, committed, with the stores a vacancy is filled against. */
	private static final class World {
		private final CivFounder.Founding founding;
		private final Chronicle chronicle;
		private final FigureLedger ledger;
		private final PopulationPoolData pools;

		private World(CivFounder.Founding founding, FoundingCommit commit) {
			this.founding = founding;
			this.chronicle = commit.chronicle();
			this.ledger = commit.ledger();
			this.pools = commit.pools();
		}

		static World founded() {
			List<CivFounder.Founding> founded = found();
			assertFalse(founded.isEmpty(), "the founding seated nobody, so nothing is measured");
			return new World(founded.getFirst(), FoundingCommit.of(founded));
		}

		Optional<VacancyPass.Filled> fill(Identifier office) {
			VacancyPass pass = new VacancyPass(chronicle, ledger, PEOPLES, pools::population,
					TABLES.requireLexicon(), TABLES.requireGrammar());

			try (RandomScope scope = RandomScope.root(SEED, "vacancy:" + office)) {
				return pass.fill(new Vacancy(civ(), office, site(), YEAR), scope.random());
			}
		}

		/**
		 * The nine founders, dead of age by year fifty. The ruler outlives them, holding the one
		 * office the founding filled — so the civilization has a living member and no candidate,
		 * which is the state the terminal fallback exists for.
		 */
		void buryTheCohort() {
			LedgerBook book = new LedgerBook(() -> state().everyRosterFigure(), ledger);

			for (FigureDraft founder : founding.cohort()) {
				book.recordDeath(founder.id(), YEAR - 1, DeathCauses.OLD_AGE);
			}
		}

		/** Every anonymous resident gone: a settlement whose whole headcount has been drawn out. */
		void drain() {
			pools.debit(site(), founding.civilization().race(), pools.population(site()));
		}

		WorldHistory state() {
			return chronicle.state();
		}

		com.dwarfcraft.sim.id.CivId civ() {
			return founding.civilization().id();
		}

		SiteId site() {
			return founding.site().id();
		}

		Race people() {
			return PEOPLES.get(founding.civilization().race()).orElseThrow();
		}

		/** The offices this civilization has and has never filled: every one but the throne. */
		List<Identifier> offices() {
			CivTemplate template = founding.civilization().template(TEMPLATES).orElseThrow();
			return template.positions().subList(0, template.positions().size() - 1);
		}

		Identifier vacantOffice() {
			return offices().getFirst();
		}

		/** The one seat the founding filled (§S3.1), and therefore the one that is not a vacancy. */
		Identifier throne() {
			return founding.civilization().template(TEMPLATES).orElseThrow().lawMakingOffice();
		}

		Set<FigureId> cohortIds() {
			Set<FigureId> ids = new HashSet<>();
			founding.cohort().forEach(founder -> ids.add(founder.id()));
			return ids;
		}
	}

	private static List<CivFounder.Founding> found() {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES, TEMPLATES,
					ShippedRegistries.values(), extent(4), RegionSurvey.UNSURVEYED,
					TestGround.EVERYWHERE, stream).placement().founded();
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
