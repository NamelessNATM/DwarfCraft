package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.gene.Traits;
import com.dwarfcraft.sim.history.PlacementPool.Placement;
import com.dwarfcraft.sim.orientation.OrientationOdds;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.sex.SexOdds;
import com.dwarfcraft.sim.sizing.CivilizationCount;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * T2.4: a template leaves the placement pool once its quota of civilizations exists (§S3.2.2), and
 * the tally that decides so is by template identity (§S3.1).
 *
 * <p>T2.4b: the pool is the template/race relation flattened into pairs. A template naming two
 * peoples deals two entries against one quota; a people named by two templates is dealt twice, from
 * two quotas.
 */
class PlacementPoolTest {
	private static final long SEED = 0xC1F5;

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier ELF = id("elf");
	private static final Identifier GOBLIN = id("goblin");

	/** The shipped pool: one pair per template, the beasts out. */
	@Test
	void thePoolIsEveryTemplateCrossedWithThePeoplesThatFoundIt() {
		PlacementPool pool = shipped();

		assertEquals(List.of("dwarfcraft:evil/dwarfcraft:goblin",
				"dwarfcraft:forest/dwarfcraft:elf",
				"dwarfcraft:mountain/dwarfcraft:dwarf"), names(pool.candidates()),
				"the pool is every (template, people) pair, in registry order");
		assertEquals(CivilizationCount.FLOOR, pool.candidates().size(),
				"§S3.2.1's floor is this count; if a fourth pairing ships, both move");
	}

	/**
	 * The pool is dealt, not sampled. Three pairs means the pool empties every third placement,
	 * which is why refill-and-retry is the ordinary path here rather than an edge case (§S3.2.3).
	 */
	@Test
	void aCycleDealsEachPairOnceAndThenTheCycleIsOver() {
		PlacementPool pool = shipped();
		RandomSource random = RandomSource.create(SEED);

		assertTrue(pool.isEmpty(), "a fresh pool is empty; the loop's first act is a refill");
		pool.refill(random);

		assertEquals(List.of(DWARF, ELF, GOBLIN), drain(pool), "a cycle deals each pair exactly once");
		assertThrows(IllegalStateException.class, pool::draw,
				"a draw from an empty pool is the loop's own emptiness test having been skipped");
	}

	/**
	 * The quota, at a value the dial can reach. Placing two elven civilizations against a quota of
	 * two exhausts the forest template, and the next refill is the other two pairs — the pool refills
	 * <em>without</em> the spent template rather than refusing the draw when it comes up.
	 */
	@Test
	void anExhaustedTemplateIsGoneFromTheNextRefill() {
		PlacementPool pool = shipped(2);
		RandomSource random = RandomSource.create(SEED);
		Placement elves = candidate(pool, ELF);

		pool.refill(random);

		assertEquals(List.of(DWARF, ELF, GOBLIN), drain(pool), "with quota left, a cycle is all three");

		pool.placed(elves);
		pool.placed(elves);

		assertEquals(2, pool.placedCount(elves.template()));
		assertTrue(pool.exhausted(elves.template()), "two placements against a quota of two spend it");

		pool.refill(random);

		assertEquals(List.of(DWARF, GOBLIN), drain(pool),
				"the exhausted template leaves the pool; the rest of it refills");
		assertTrue(pool.candidates().contains(elves),
				"the pairing is still a candidate — it is the quota that is spent, not the people");
	}

	/** Every template spent is an empty refill: the state §S3.2.3's stall detector reads. */
	@Test
	void aWorldThatSpendsEveryQuotaRefillsEmpty() {
		PlacementPool pool = shipped(1);
		RandomSource random = RandomSource.create(SEED);

		pool.refill(random);

		while (!pool.isEmpty()) {
			pool.placed(pool.draw());
		}

		pool.refill(random);

		assertTrue(pool.isEmpty(), "every template is spent, so a refill adds nothing");
		assertEquals(0, pool.size());
	}

	/** The shipped quota is inert: the dial's ceiling cannot exhaust a single template (§S3.2.2). */
	@Test
	void theShippedQuotaIsUnreachableFromTheDial() {
		PlacementPool pool = shipped();

		assertEquals(PlacementPool.QUOTA * pool.templates().size(), CivilizationCount.MAX,
				"the dial's ceiling is the quota over the templates a world can found");

		RandomSource random = RandomSource.create(SEED);
		Map<Identifier, Integer> placed = new HashMap<>();

		for (int civ = 0; civ < CivilizationCount.MAX; civ++) {
			if (pool.isEmpty()) {
				pool.refill(random);
			}

			Placement placement = pool.draw();
			pool.placed(placement);
			placed.merge(placement.template().id(), 1, Integer::sum);
		}

		for (CivTemplate template : pool.templates()) {
			assertEquals(PlacementPool.QUOTA, placed.get(template.id()),
					() -> template.id() + " did not take an even share of a full dial");
			assertTrue(pool.exhausted(template),
					() -> template.id() + " has quota left after the whole dial was placed");
		}

		pool.refill(random);
		assertTrue(pool.isEmpty(), "the ceiling is exactly where the pool runs out for good");
	}

	/**
	 * T2.4b, the first half: a template naming two peoples is two entries in the pool, both holding
	 * the one template instance and therefore drawing on one quota between them.
	 */
	@Test
	void aTemplateNamingTwoRacesIsTwoEntriesOnOneQuota() {
		Races races = ShippedRaces.load();
		CivTemplate shared = naming(id("forest"), List.of(ELF, DWARF));
		PlacementPool pool = PlacementPool.of(races, tableOf(shared), 2);

		List<Placement> entries = pool.candidates();

		assertEquals(List.of(ELF, DWARF), entries.stream().map(entry -> entry.people().id()).toList(),
				"one entry per people the template names, in the order the file wrote them");
		assertSame(entries.get(0).template(), entries.get(1).template(),
				"the two entries hold two template objects; the quota tallies on that pointer");
		assertEquals(List.of(shared), pool.templates(), "two entries, one template, one quota");

		pool.placed(entries.get(0));
		pool.placed(entries.get(1));

		assertTrue(pool.exhausted(shared),
				"an elven and a dwarven civ of one template spend that template's quota between them");

		pool.refill(RandomSource.create(SEED));
		assertTrue(pool.isEmpty(), "both pairings leave the pool together, because the quota is one");
	}

	/**
	 * T2.4b, the other half: one people under two templates is dealt twice, and the two quotas are
	 * separate. This is the direction the old {@code Race -> Optional<CivTemplate>} shape could not
	 * express at all.
	 */
	@Test
	void aRaceNamedByTwoTemplatesIsDealtTwiceWithSeparateQuotas() {
		CivTemplate forest = naming(id("forest"), List.of(ELF));
		CivTemplate mountain = naming(id("mountain"), List.of(ELF));
		PlacementPool pool = PlacementPool.of(ShippedRaces.load(), tableOf(forest, mountain), 1);

		assertEquals(List.of(ELF, ELF), pool.candidates().stream()
				.map(entry -> entry.people().id()).toList(), "the elves are dealt once per template");

		pool.placed(pool.candidates().get(0));

		assertTrue(pool.exhausted(forest));
		assertFalse(pool.exhausted(mountain),
				"the second template's quota is its own; one people does not spend both");

		pool.refill(RandomSource.create(SEED));

		assertEquals(List.of(mountain), pool.candidates().stream().filter(entry -> !pool
				.exhausted(entry.template())).map(Placement::template).toList());
		assertEquals(1, pool.size(), "the elves are still dealt, under the template with quota left");
	}

	/**
	 * DF's eligibility filter, in DF's order (§S3.2.2): a people is admitted because it breeds, and
	 * the band is never the first question. A filter that tested the band first would drop a people
	 * age does not kill outright, and the census would report a world short of a template with no
	 * cause attached.
	 *
	 * <p><b>Asserted against a fixture rather than against the goblins</b>, who declared no lifespan
	 * until T4.1b gave every shipped people a mortal band. The property is about the filter's order
	 * and not about who happens to be immortal this week, so it is stated over a people built here —
	 * which also keeps it true on the day a pack ships another one.
	 */
	@Test
	void aPeopleWithNoLifespanIsAdmittedBecauseItBreeds() {
		Race deathless = new Race(id("deathless"), id("elvish"), 20);
		CivTemplate template = naming(id("evil"), List.of(deathless.id()));

		assertTrue(deathless.lifespan().isEmpty(), "the fixture is not the case under test");
		assertTrue(deathless.breeds());

		PlacementPool pool = PlacementPool.of(tableOf(deathless), tableOf(template));

		assertEquals(1, pool.candidates().stream()
				.filter(entry -> entry.people().id().equals(deathless.id())).count(),
				"a people age never kills is not in the pool; a lifespan-first filter is the usual "
						+ "cause");
	}

	/** And the shipped goblins, who are now mortal, are still dealt under the template naming them. */
	@Test
	void theShippedGoblinsAreStillDealt() {
		assertEquals(List.of(GOBLIN), shipped(id("evil")).races(),
				"the evil template stopped naming the goblins");

		assertEquals(1, shipped().candidates().stream()
				.filter(entry -> entry.people().id().equals(GOBLIN)).count(),
				"the goblins are not in the pool");
	}

	/** The other arm, reachable only by a people that cannot produce a next generation of itself. */
	@Test
	void aPeopleThatNeitherBreedsNorAgesFoundsNothing() {
		Race lastOfItsKind = new Race(id("husk"), id("elvish"), Optional.empty(), 20, false,
				OrientationOdds.DEFAULT, new SexOdds(1, 0), Traits.EMPTY);
		CivTemplate template = naming(id("forest"), List.of(lastOfItsKind.id()));

		assertFalse(lastOfItsKind.breeds());

		PlacementPool pool = PlacementPool.of(tableOf(lastOfItsKind), tableOf(template));

		assertTrue(pool.candidates().isEmpty(), "a people that cannot go on founds no civilization");
		assertTrue(pool.templates().isEmpty(), "a template with no eligible people is not a template "
				+ "the dial's ceiling should be counting");
	}

	/** A people that does not breed but ages is admitted on the second arm, which is the point of it. */
	@Test
	void aPeopleThatDoesNotBreedButAgesIsStillAdmitted() {
		Race sterile = new Race(id("stone_born"), id("dwarvish"), Optional.of(new Race.Lifespan(150,
				170)), 20, false, OrientationOdds.DEFAULT, new SexOdds(1, 0), Traits.EMPTY);
		CivTemplate template = naming(id("mountain"), List.of(sterile.id()));

		PlacementPool pool = PlacementPool.of(tableOf(sterile), tableOf(template));

		assertEquals(1, pool.candidates().size());
	}

	/**
	 * §A6.5: a beast is what a monster is made of and founds nothing. The check cannot live at either
	 * loader — they have no ordering between them — so it fires here, where both tables are in hand.
	 */
	@Test
	void aTemplateNamingAWildRaceIsRefused() {
		CivTemplate template = naming(id("forest"), List.of(id("dragon")));

		IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
				() -> PlacementPool.of(ShippedRaces.load(), tableOf(template)));

		assertTrue(refused.getMessage().contains("dragon"), refused.getMessage());
	}

	/** A template naming a people no pack ships contributes nothing, rather than failing the world. */
	@Test
	void aTemplateNamingAPeopleNoPackShipsDealsNothingForIt() {
		CivTemplate template = naming(id("forest"), List.of(id("kobold"), ELF));
		PlacementPool pool = PlacementPool.of(ShippedRaces.load(), tableOf(template));

		assertEquals(List.of(ELF), pool.candidates().stream().map(entry -> entry.people().id())
				.toList(), "the dangling id is skipped and the rest of the template still founds");
	}

	/**
	 * §S3.1's reference rule, from the end that forces it. The tally is by template identity, so a
	 * clone of a template, however equal, gets a quota of its own.
	 */
	@Test
	void theQuotaIsTalliedByTemplateIdentity() {
		CivTemplate forest = shipped(id("forest"));
		CivTemplate clone = copyOf(forest);

		assertEquals(forest, clone, "the clone is an equal template");
		assertNotSame(forest, clone);

		PlacementPool pool = PlacementPool.of(ShippedRaces.load(), tableOf(forest), 2);
		Placement elves = pool.candidates().getFirst();

		pool.placed(elves);
		pool.placed(elves);

		assertTrue(pool.exhausted(forest));
		assertFalse(pool.exhausted(clone),
				"a clone is a second template and therefore a second quota — which is exactly what "
						+ "storing the template by reference exists to prevent (§S3.1)");
		assertEquals(0, pool.placedCount(clone));
	}

	/** A template resolved from another table is refused rather than counted against a second quota. */
	@Test
	void aPlacementThePoolDidNotDealIsRefused() {
		PlacementPool pool = shipped();
		Placement elves = candidate(pool, ELF);

		// Equal to the pool's template and not the same object: what a second load of the same pack
		// hands out.
		Placement reloaded = new Placement(copyOf(elves.template()), elves.people());

		assertThrows(IllegalArgumentException.class, () -> pool.placed(reloaded));
	}

	@Test
	void aQuotaBelowOneIsRefused() {
		Races races = ShippedRaces.load();
		CivTemplates templates = ShippedCivTemplates.load();

		assertThrows(IllegalArgumentException.class, () -> PlacementPool.of(races, templates, 0));
		assertThrows(IllegalArgumentException.class, () -> PlacementPool.of(races, templates, -1));
	}

	@Test
	void aPoolIsRefilledOnlyWhenItIsEmpty() {
		PlacementPool pool = shipped();
		RandomSource random = RandomSource.create(SEED);

		pool.refill(random);
		assertThrows(IllegalStateException.class, () -> pool.refill(random));
	}

	/**
	 * The cycle is shuffled at refill and taken from the front, so the order within a cycle is the
	 * seed's — and the same seed gives the same order.
	 */
	@Test
	void aCycleIsShuffledAtRefillAndTheSeedDecidesTheOrder() {
		List<Identifier> first = dealtOrder(SEED);

		assertEquals(first, dealtOrder(SEED), "one seed dealt two different cycles");
		assertEquals(List.of(DWARF, ELF, GOBLIN), first.stream().sorted().toList(),
				"a shuffled cycle is still every pair exactly once");
	}

	private static List<Identifier> dealtOrder(long seed) {
		PlacementPool pool = shipped();
		pool.refill(RandomSource.create(seed));

		List<Identifier> dealt = new ArrayList<>();

		while (!pool.isEmpty()) {
			dealt.add(pool.draw().people().id());
		}

		return dealt;
	}

	/** Everything a cycle deals, sorted — the order within a cycle is the shuffle's, not the pool's. */
	private static List<Identifier> drain(PlacementPool pool) {
		List<Identifier> dealt = new ArrayList<>();

		while (!pool.isEmpty()) {
			dealt.add(pool.draw().people().id());
		}

		return dealt.stream().sorted().toList();
	}

	private static List<String> names(List<Placement> placements) {
		return placements.stream().map(Placement::toString).toList();
	}

	private static Placement candidate(PlacementPool pool, Identifier people) {
		return pool.candidates().stream().filter(entry -> entry.people().id().equals(people))
				.findFirst().orElseThrow(() -> new AssertionError("no " + people + " in the pool"));
	}

	private static PlacementPool shipped() {
		return PlacementPool.of(ShippedRaces.load(), ShippedCivTemplates.load());
	}

	private static PlacementPool shipped(int quota) {
		return PlacementPool.of(ShippedRaces.load(), ShippedCivTemplates.load(), quota);
	}

	private static CivTemplate shipped(Identifier template) {
		return ShippedCivTemplates.load().get(template).orElseThrow();
	}

	/** A shipped template renamed onto a different set of peoples — the relation under test. */
	private static CivTemplate naming(Identifier template, List<Identifier> races) {
		CivTemplate shipped = shipped(template);

		return new CivTemplate(shipped.id(), shipped.defaultSiteType(), shipped.siteShaping(),
				shipped.ethics(), shipped.values(), shipped.positions(), races, shipped.evil());
	}

	private static Races tableOf(Race... peoples) {
		Map<Identifier, Race> byId = new LinkedHashMap<>();

		for (Race people : peoples) {
			byId.put(people.id(), people);
		}

		return Races.of(byId);
	}

	private static CivTemplates tableOf(CivTemplate... templates) {
		Map<Identifier, CivTemplate> byId = new LinkedHashMap<>();

		for (CivTemplate template : templates) {
			byId.put(template.id(), template);
		}

		return CivTemplates.of(byId);
	}

	/** An equal template that is not the same object: the clone §S3.1 refuses to let exist. */
	private static CivTemplate copyOf(CivTemplate template) {
		return new CivTemplate(template.id(), template.defaultSiteType(), template.siteShaping(),
				template.ethics(), template.values(), template.positions(), template.races(),
				template.evil());
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
