package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedRaces;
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
 */
class PlacementPoolTest {
	private static final long SEED = 0xC1F5;

	/** The shipped pool: the three peoples that declare a civilization block, and the beasts out. */
	@Test
	void thePoolIsEveryPeopleThatFoundsCivilizations() {
		Races races = ShippedRaces.load();
		PlacementPool pool = PlacementPool.of(races);

		List<Identifier> candidates = pool.candidates().stream().map(Race::id).toList();

		assertEquals(List.of(id("dwarf"), id("elf"), id("goblin")), candidates,
				"the pool is the peoples that declare a civilization block, in registry order");
		assertEquals(CivilizationCount.FLOOR, candidates.size(),
				"§S3.2.1's floor is this count; if a fourth people declares a block, both move");
	}

	/**
	 * The pool is dealt, not sampled. Three peoples means the pool empties every third placement,
	 * which is why refill-and-retry is the ordinary path here rather than an edge case (§S3.2.3).
	 */
	@Test
	void aCycleDealsEachPeopleOnceAndThenTheCycleIsOver() {
		PlacementPool pool = PlacementPool.of(ShippedRaces.load());
		RandomSource random = RandomSource.create(SEED);

		assertTrue(pool.isEmpty(), "a fresh pool is empty; the loop's first act is a refill");
		pool.refill();

		List<Identifier> dealt = new ArrayList<>();

		while (!pool.isEmpty()) {
			dealt.add(pool.draw(random).id());
		}

		assertEquals(List.of(id("dwarf"), id("elf"), id("goblin")), dealt.stream().sorted().toList(),
				"a cycle deals each people exactly once");
		assertThrows(IllegalStateException.class, () -> pool.draw(random),
				"a draw from an empty pool is the loop's own emptiness test having been skipped");
	}

	/**
	 * The quota, at a value the dial can reach. Placing two elven civilizations against a quota of
	 * two exhausts the elves, and the next refill is the other two peoples — the pool refills
	 * <em>without</em> the spent template rather than refusing the draw when it comes up.
	 */
	@Test
	void anExhaustedTemplateIsGoneFromTheNextRefill() {
		Races races = ShippedRaces.load();
		PlacementPool pool = PlacementPool.of(races, 2);
		RandomSource random = RandomSource.create(SEED);
		Race elf = races.get(id("elf")).orElseThrow();

		pool.refill();

		assertEquals(List.of(id("dwarf"), id("elf"), id("goblin")), drain(pool, random),
				"with quota left, a cycle is all three peoples");

		pool.placed(elf);
		pool.placed(elf);

		assertEquals(2, pool.placedCount(elf));
		assertTrue(pool.exhausted(elf), "two placements against a quota of two spend it");

		pool.refill();

		assertEquals(List.of(id("dwarf"), id("goblin")), drain(pool, random),
				"the exhausted template leaves the pool; the rest of it refills");
		assertTrue(pool.candidates().contains(elf),
				"the people is still a candidate — it is the quota that is spent, not the race");
	}

	/** Every template spent is an empty refill: the state §S3.2.3's stall detector reads. */
	@Test
	void aWorldThatSpendsEveryQuotaRefillsEmpty() {
		Races races = ShippedRaces.load();
		PlacementPool pool = PlacementPool.of(races, 1);
		RandomSource random = RandomSource.create(SEED);

		pool.refill();

		while (!pool.isEmpty()) {
			pool.placed(pool.draw(random));
		}

		pool.refill();

		assertTrue(pool.isEmpty(), "every template is spent, so a refill adds nothing");
		assertEquals(0, pool.size());
	}

	/** The shipped quota is inert: the dial's ceiling cannot exhaust a single template (§S3.2.2). */
	@Test
	void theShippedQuotaIsUnreachableFromTheDial() {
		Races races = ShippedRaces.load();
		PlacementPool pool = PlacementPool.of(races);

		assertEquals(PlacementPool.QUOTA * pool.candidates().size(), CivilizationCount.MAX,
				"the dial's ceiling is the quota over the peoples that declare a block");

		RandomSource random = RandomSource.create(SEED);
		Map<Identifier, Integer> placed = new HashMap<>();

		for (int civ = 0; civ < CivilizationCount.MAX; civ++) {
			if (pool.isEmpty()) {
				pool.refill();
			}

			Race people = pool.draw(random);
			pool.placed(people);
			placed.merge(people.id(), 1, Integer::sum);
		}

		for (Race people : pool.candidates()) {
			assertEquals(PlacementPool.QUOTA, placed.get(people.id()),
					() -> people.id() + " did not take an even share of a full dial");
			assertTrue(pool.exhausted(people),
					() -> people.id() + " has quota left after the whole dial was placed");
		}

		pool.refill();
		assertTrue(pool.isEmpty(), "the ceiling is exactly where the pool runs out for good");
	}

	/**
	 * §S3.1's reference rule, from the end that forces it. The tally is by template identity, so two
	 * peoples holding the one template share one quota — and a people holding a clone of it, however
	 * equal, gets a quota of its own.
	 */
	@Test
	void theQuotaIsTalliedByTemplateIdentityAndNotByRace() {
		Races races = ShippedRaces.load();
		Race elf = races.get(id("elf")).orElseThrow();
		CivTemplate shared = elf.civilization().orElseThrow();

		Race twin = withTemplate(elf, id("elf_twin"), shared);
		Race clone = withTemplate(elf, id("elf_clone"), copyOf(shared));

		assertEquals(shared, clone.civilization().orElseThrow(), "the clone is an equal template");
		assertNotSame(shared, clone.civilization().orElseThrow());
		assertSame(shared, twin.civilization().orElseThrow());

		PlacementPool pool = PlacementPool.of(tableOf(elf, twin, clone), 2);

		pool.placed(elf);
		pool.placed(elf);

		assertTrue(pool.exhausted(twin),
				"the twin holds the elves' own template instance, so it holds their quota too");
		assertFalse(pool.exhausted(clone),
				"a clone is a second template and therefore a second quota — which is exactly what "
						+ "storing the template by reference exists to prevent (§S3.1)");
		assertEquals(2, pool.placedCount(twin));
		assertEquals(0, pool.placedCount(clone));

		pool.refill();

		assertEquals(List.of(id("elf_clone")), drain(pool, RandomSource.create(SEED)),
				"both peoples on the shared template are gone at once; the clone is untouched");
	}

	/** A race resolved from another table is refused rather than counted against a second quota. */
	@Test
	void aPeopleThePoolWasNotBuiltFromIsRefused() {
		Races races = ShippedRaces.load();
		PlacementPool pool = PlacementPool.of(races);
		Race stranger = races.get(id("elf")).orElseThrow();

		// Equal to the pool's elves and not the same object: what a second load of the same pack
		// hands out.
		Race reloaded = withTemplate(stranger, stranger.id(), copyOf(stranger.civilization()
				.orElseThrow()));

		assertThrows(IllegalArgumentException.class, () -> pool.placed(reloaded));
	}

	@Test
	void aQuotaBelowOneIsRefused() {
		Races races = ShippedRaces.load();

		assertThrows(IllegalArgumentException.class, () -> PlacementPool.of(races, 0));
		assertThrows(IllegalArgumentException.class, () -> PlacementPool.of(races, -1));
	}

	@Test
	void aPoolIsRefilledOnlyWhenItIsEmpty() {
		PlacementPool pool = PlacementPool.of(ShippedRaces.load());

		pool.refill();
		assertThrows(IllegalStateException.class, pool::refill);
	}

	/** Everything a cycle deals, sorted — the order within a cycle is the draw's and not the pool's. */
	private static List<Identifier> drain(PlacementPool pool, RandomSource random) {
		List<Identifier> dealt = new ArrayList<>();

		while (!pool.isEmpty()) {
			dealt.add(pool.draw(random).id());
		}

		return dealt.stream().sorted().toList();
	}

	private static Races tableOf(Race... peoples) {
		Map<Identifier, Race> byId = new LinkedHashMap<>();

		for (Race people : peoples) {
			byId.put(people.id(), people);
		}

		return Races.of(byId);
	}

	private static Race withTemplate(Race people, Identifier id, CivTemplate template) {
		return new Race(id, people.language(), people.lifespan(), people.adultAge(), people.wild(),
				people.orientation(), people.sex(), people.traits(), Optional.of(template));
	}

	/** An equal template that is not the same object: the clone §S3.1 refuses to let exist. */
	private static CivTemplate copyOf(CivTemplate template) {
		return new CivTemplate(template.defaultSiteType(), template.ethics(), template.values(),
				template.positions(), template.evil());
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
