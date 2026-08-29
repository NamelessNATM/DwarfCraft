package com.dwarfcraft.sim.mint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.birth.Birth;
import com.dwarfcraft.sim.figure.Death;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.history.CivFounded;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.profession.ProfessionTaken;
import com.dwarfcraft.sim.quota.QuotaTopUp;
import com.dwarfcraft.sim.vacancy.Promotion;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * §S3.4 as a test, from outside {@code com.dwarfcraft.sim.figure} on purpose.
 *
 * <p>This class can only reach public API, which is the same position every caller in the mod will
 * be in. If a figure can be produced here without a pool being decremented, the chokepoint has a
 * hole — and the reflection below fails the build the moment someone widens one, rather than
 * leaving it to review.
 */
class MintChokepointTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier HUMAN = id("human");
	private static final List<Identifier> RACES = List.of(DWARF, HUMAN);

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final int SITES = 4;
	private static final int PER_RACE = 300;
	private static final int MINTS = 1000;

	/**
	 * The structural half: no constructor and no factory. A caller cannot write the line that makes
	 * a figure, so it cannot write the line that makes one without paying for it.
	 */
	@Test
	void aFigureCannotBeConstructedAtAll() {
		assertEquals(0, Figure.class.getConstructors().length,
				"Figure has a public constructor; minting is no longer the only way to get one");

		for (Constructor<?> constructor : Figure.class.getDeclaredConstructors()) {
			assertTrue(Modifier.isPrivate(constructor.getModifiers()),
					() -> "Figure constructor " + constructor + " is reachable from its own package "
							+ "without going through the mint");
		}

		for (Method method : Figure.class.getDeclaredMethods()) {
			boolean isFactory = Modifier.isStatic(method.getModifiers())
					&& Figure.class.isAssignableFrom(method.getReturnType());

			assertTrue(!isFactory || !Modifier.isPublic(method.getModifiers()),
					() -> "Figure." + method.getName() + " is a public factory; it bypasses the debit");
		}
	}

	/**
	 * The other half: of everything the ledger exposes, every method that hands back a figure is
	 * called {@code mint}. Five of them now (§A6.4, §7.1, §S3.3.1, §59.6), distinguished by which
	 * door's token they take — a producer under any other name is a sixth way in that skipped the
	 * review.
	 */
	@Test
	void theLedgersOnlyProducerIsTheMint() {
		List<String> producers = new ArrayList<>();

		for (Method method : FigureLedger.class.getDeclaredMethods()) {
			if (Modifier.isPublic(method.getModifiers()) && method.getReturnType() == Figure.class) {
				producers.add(method.getName());
			}
		}

		assertEquals(List.of("mint", "mint", "mint", "mint", "mint"), producers);
	}

	/**
	 * <b>And the sixth door does not join them</b> (T4.1b). {@link FigureLedger#record(Death)} is the
	 * ledger's first writer that revises a record rather than creating one, and it hands nothing
	 * back: a revision that returned the revised record would be a sixth way to obtain a
	 * {@link Figure}, and the assertion above would have had to be relaxed to allow it.
	 *
	 * <p>Its argument is a capability like the five mint tokens, and for the same reason — dying is
	 * something the universal pass says about somebody, not something any caller may assert.
	 */
	@Test
	void theDeathDoorRevisesAndProducesNothing() {
		for (Method method : FigureLedger.class.getDeclaredMethods()) {
			if (method.getName().equals("record") && Modifier.isPublic(method.getModifiers())) {
				assertEquals(void.class, method.getReturnType(),
						"the death door hands back a record; obtaining a Figure is the mint's alone");
			}
		}

		assertEquals(0, Death.class.getConstructors().length,
				"Death has a public constructor; anything can now assert that somebody died");

		for (Method method : Death.class.getDeclaredMethods()) {
			boolean isFactory = Modifier.isStatic(method.getModifiers())
					&& Death.class.isAssignableFrom(method.getReturnType());

			assertTrue(!isFactory || !Modifier.isPublic(method.getModifiers()),
					() -> "Death." + method.getName() + " is a public factory; a death can be "
							+ "recorded without going through a figure book (§A7.1)");
		}
	}

	/**
	 * The trigger half (§S3.2): the mint's one argument cannot be built from here. This class sits
	 * outside {@code com.dwarfcraft.sim.profession}, which is where every encounter, trade, combat
	 * and proximity path in the mod also sits — so if a {@link ProfessionTaken} were obtainable
	 * here, it would be obtainable from all of them, and a trigger would stop being what mints. The
	 * mint is not merely the only producer; it is the only producer that only its five named doors
	 * can call (§A6.4, §7.1, §S3.3.1, §59.6).
	 */
	@Test
	void theMintCannotBeCalledFromOutsideTheTrigger() {
		assertEquals(0, ProfessionTaken.class.getConstructors().length,
				"ProfessionTaken has a public constructor; anything can now claim a profession "
						+ "happened and mint on it");

		for (Method method : ProfessionTaken.class.getDeclaredMethods()) {
			boolean isFactory = Modifier.isStatic(method.getModifiers())
					&& ProfessionTaken.class.isAssignableFrom(method.getReturnType());

			assertTrue(!isFactory || !Modifier.isPublic(method.getModifiers()),
					() -> "ProfessionTaken." + method.getName() + " is a public factory; the mint is "
							+ "reachable without going through the profession-taking trigger (§S3.3)");
		}

		assertEquals(0, QuotaTopUp.class.getConstructors().length,
				"QuotaTopUp has a public constructor; anything can now claim a region was short of "
						+ "actors and mint on it");

		for (Method method : QuotaTopUp.class.getDeclaredMethods()) {
			boolean isFactory = Modifier.isStatic(method.getModifiers())
					&& QuotaTopUp.class.isAssignableFrom(method.getReturnType());

			assertTrue(!isFactory || !Modifier.isPublic(method.getModifiers()),
					() -> "QuotaTopUp." + method.getName() + " is a public factory; the mint is "
							+ "reachable without going through the quota top-up (§A6.4)");
		}

		assertEquals(0, Birth.class.getConstructors().length,
				"Birth has a public constructor; anything can now claim a child was born and mint "
						+ "on it");

		for (Method method : Birth.class.getDeclaredMethods()) {
			boolean isFactory = Modifier.isStatic(method.getModifiers())
					&& Birth.class.isAssignableFrom(method.getReturnType());

			assertTrue(!isFactory || !Modifier.isPublic(method.getModifiers()),
					() -> "Birth." + method.getName() + " is a public factory; the mint is reachable "
							+ "without going through a birth (§7.1)");
		}

		assertEquals(0, CivFounded.class.getConstructors().length,
				"CivFounded has a public constructor; anything can now claim a civilization was "
						+ "founded and mint a ruler on it");

		for (Method method : CivFounded.class.getDeclaredMethods()) {
			boolean isFactory = Modifier.isStatic(method.getModifiers())
					&& CivFounded.class.isAssignableFrom(method.getReturnType());

			assertTrue(!isFactory || !Modifier.isPublic(method.getModifiers()),
					() -> "CivFounded." + method.getName() + " is a public factory; the mint is "
							+ "reachable without founding a civilization (§S3.3.1)");
		}

		assertEquals(0, Promotion.class.getConstructors().length,
				"Promotion has a public constructor; anything can now claim a seat fell vacant and "
						+ "mint a stranger out of a settlement's headcount");

		for (Method method : Promotion.class.getDeclaredMethods()) {
			boolean isFactory = Modifier.isStatic(method.getModifiers())
					&& Promotion.class.isAssignableFrom(method.getReturnType());

			assertTrue(!isFactory || !Modifier.isPublic(method.getModifiers()),
					() -> "Promotion." + method.getName() + " is a public factory; the mint is "
							+ "reachable without a vacancy to fill (§59.6)");
		}

		// And there is no sixth way in: the mint takes those five tokens and nothing else (§A6.4,
		// §7.1, §S3.3.1, §59.6).
		List<Class<?>> accepted = new ArrayList<>();

		for (Method method : FigureLedger.class.getDeclaredMethods()) {
			if (Modifier.isPublic(method.getModifiers()) && method.getName().equals("mint")) {
				assertEquals(1, method.getParameterCount(),
						() -> "FigureLedger.mint takes " + method.getParameterCount() + " arguments; "
								+ "a door is a token and nothing beside it");
				accepted.add(method.getParameterTypes()[0]);
			}
		}

		accepted.sort(java.util.Comparator.comparing(Class::getSimpleName));

		assertEquals(List.of(Birth.class, CivFounded.class, ProfessionTaken.class, Promotion.class,
						QuotaTopUp.class),
				accepted,
				"FigureLedger.mint accepts something other than the five named doors (§A6.4, §7.1, "
						+ "§S3.3.1, §59.6)");
	}

	/**
	 * The accounting half: a thousand mints, and after every single one the two tiers still sum to
	 * the population the world started with (§S3.4). A mint that forgot its debit, or took two,
	 * shows up on the iteration it happened rather than as a drift someone notices later.
	 *
	 * <p>Sites of one people each, because that is the only settlement there is (§59.5): a site's
	 * population is one headcount with one race tag, so "the debit landed in the pool the figure
	 * named" is checked across sites rather than across races within one.
	 */
	@Test
	void aThousandMintsConserveTheTotalPopulation() {
		PopulationPoolData pools = new PopulationPoolData();
		List<SiteId> sites = new ArrayList<>();

		for (int i = 0; i < SITES; i++) {
			SiteId site = SiteId.of(REGION, i);
			sites.add(site);
			pools.establish(site, RACES.get(i % RACES.size()), PER_RACE);
		}

		FigureLedgerData data = new FigureLedgerData();
		FigureLedger ledger = new FigureLedger(data, new TombstoneLedgerData(),
				new PooledRegionStorage(pools));
		ProfessionMint mint = new ProfessionMint(ledger);

		long start = statisticalTotal(pools);
		assertEquals((long) SITES * PER_RACE, start);

		Random random = new Random(SEED);
		Map<Identifier, Integer> mintedByRace = new HashMap<>();

		for (int ordinal = 0; ordinal < MINTS; ordinal++) {
			int index = random.nextInt(sites.size());
			SiteId origin = sites.get(index);
			// Whoever lives there. A figure of any other people cannot come out of this settlement,
			// and the case that they cannot is asserted below.
			Identifier race = RACES.get(index % RACES.size());

			Figure minted = mint.professionTaken(origin, draft(ordinal, race));
			mintedByRace.merge(race, 1, Integer::sum);

			assertEquals(race, minted.race());
			assertEquals(start, statisticalTotal(pools) + ledger.size(),
					"population was not conserved at mint " + ordinal);
		}

		assertEquals(MINTS, ledger.size());
		assertEquals(start - MINTS, statisticalTotal(pools));

		// Conserved per race as well as in total: the debit landed in the pool the figure named,
		// not merely in some pool.
		for (Identifier race : RACES) {
			assertEquals((long) SITES / RACES.size() * PER_RACE - mintedByRace.get(race),
					totalOf(pools, race));
		}
	}

	/** Idempotence (§S3.5) must not cost a second person: the same id twice debits once. */
	@Test
	void reMintingTheSamePersonDebitsOnce() {
		PopulationPoolData pools = new PopulationPoolData();
		SiteId site = SiteId.of(REGION, 0);
		pools.establish(site, DWARF, 10);

		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				new PooledRegionStorage(pools));
		ProfessionMint mint = new ProfessionMint(ledger);

		Figure once = mint.professionTaken(site, draft(1, DWARF));
		Figure twice = mint.professionTaken(site, draft(1, DWARF));

		assertEquals(once, twice);
		assertEquals(9, pools.population(site));
		assertEquals(10, statisticalTotal(pools) + ledger.size());
	}

	/**
	 * The bound is real at the chokepoint too: a site with nobody left cannot mint. The pool refuses
	 * the debit, and because the debit is what produces the figure, no figure exists either — the
	 * ledger is exactly as it was.
	 */
	@Test
	void aSiteWithNobodyLeftMintsNobody() {
		PopulationPoolData pools = new PopulationPoolData();
		SiteId site = SiteId.of(REGION, 0);
		pools.establish(site, DWARF, 2);

		FigureLedgerData data = new FigureLedgerData();
		FigureLedger ledger = new FigureLedger(data, new TombstoneLedgerData(),
				new PooledRegionStorage(pools));
		ProfessionMint mint = new ProfessionMint(ledger);

		mint.professionTaken(site, draft(1, DWARF));
		mint.professionTaken(site, draft(2, DWARF));

		assertThrows(IllegalArgumentException.class, () -> mint.professionTaken(site, draft(3, DWARF)));
		assertEquals(2, ledger.size(), "a refused debit must not leave a figure behind");
		assertEquals(0, pools.population(site));
		assertEquals(2, statisticalTotal(pools) + ledger.size());

		// Nor may a race the site never held be drawn from it.
		assertThrows(IllegalArgumentException.class, () -> mint.professionTaken(site, draft(4, HUMAN)));
		assertEquals(2, ledger.size());
	}

	private static FigureDraft draft(int ordinal, Identifier race) {
		return FigureDraft.living(FigureId.of(REGION, ordinal), NAME, race, 1102,
				Identifier.withDefaultNamespace("weaponsmith"), Optional.empty(), Genome.EMPTY);
	}

	private static long statisticalTotal(PopulationPoolData pools) {
		long total = 0;

		for (PopulationPoolData.SitePool pool : pools.pools()) {
			total += pool.current();
		}

		return total;
	}

	private static long totalOf(PopulationPoolData pools, Identifier race) {
		long total = 0;

		for (PopulationPoolData.SitePool pool : pools.pools()) {
			if (pool.race().equals(java.util.Optional.of(race))) {
				total += pool.current();
			}
		}

		return total;
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
