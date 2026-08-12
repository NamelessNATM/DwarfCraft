package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/**
 * §S6.4 and §S7.3 together: how far a region has been simulated survives eviction, and the pass it
 * runs on re-entry starts from that year rather than from the beginning of the world.
 */
class RegionCatchUpTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	private static final RegionPos HOME = new RegionPos(0, 0);

	private final RegionStateData states = new RegionStateData();

	/**
	 * The done criterion, end to end and through the real pool: a region caught up to year 300 is
	 * evicted, and when the world has reached year 450 the pass it is handed covers 300..450 — the
	 * 150 years it actually owes, not 450 years it has already run.
	 */
	@Test
	void anEvictedRegionCatchesUpFromWhereItLeftOffAndNotFromZero() throws Exception {
		// Written on a worker, read on this thread; the futures publish it, but keep it safe anyway.
		List<CatchUpSpan> passes = new CopyOnWriteArrayList<>();

		try (RegionCache cache = new RegionCache(states, 2);
				RegionGenerationPool pool = new RegionGenerationPool(1, (pos, seed, owed, tables) -> {
					passes.add(owed);
					return RegionGenerator.generate(pos, seed, SKELETON, owed);
				})) {
			// First entry: the world is at year 300 and the region has never run, so it owes all of
			// it (§S7.1).
			cache.install(generate(pool, cache, HOME, 300));

			assertEquals(new CatchUpSpan(RegionState.FIRST_YEAR, 300), passes.getFirst());
			assertEquals(OptionalInt.of(300), cache.resident(HOME).orElseThrow()
					.state().lastSimulatedYear());

			evictEverything(cache, pool);

			assertTrue(!cache.isResident(HOME));
			assertEquals(300, states.baselineFor(HOME), "the baseline was not written back");

			// Re-entered 150 years later.
			cache.install(generate(pool, cache, HOME, 450));

			assertEquals(new CatchUpSpan(300, 450), passes.getLast(),
					"the region re-ran history it had already run");
			assertEquals(150, passes.getLast().years());
			assertEquals(OptionalInt.of(450), cache.resident(HOME).orElseThrow()
					.state().lastSimulatedYear());
		}
	}

	@Test
	void theBaselineComesFromTheResidentStateWhileTheRegionIsLoaded() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			LoadedRegion home = cache.install(RegionGenerator.generate(HOME, seedOf(HOME), SKELETON,
					new CatchUpSpan(RegionState.FIRST_YEAR, 120)));

			assertEquals(OptionalInt.of(120), home.state().lastSimulatedYear());
			assertEquals(new CatchUpSpan(120, 200), cache.catchUpSpan(HOME, 200),
					"a resident region's baseline must come from its live state, not the last save");
		}
	}

	@Test
	void aRegionNobodyHasEverSimulatedOwesItsWholeHistory() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			assertEquals(new CatchUpSpan(RegionState.FIRST_YEAR, 300), cache.catchUpSpan(HOME, 300));
			assertEquals(300, cache.catchUpSpan(HOME, 300).years());
		}
	}

	@Test
	void aRegionAlreadyUpToDateOwesNothing() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			cache.install(RegionGenerator.generate(HOME, seedOf(HOME), SKELETON,
					new CatchUpSpan(RegionState.FIRST_YEAR, 90)));

			CatchUpSpan owed = cache.catchUpSpan(HOME, 90);

			assertTrue(owed.isEmpty());
			assertEquals(0, owed.years());
		}
	}

	@Test
	void aPassThatRanNoYearsLeavesTheRegionCleanAndUnwritten() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			LoadedRegion home = cache.install(RegionGenerator.generate(HOME, seedOf(HOME), SKELETON,
					CatchUpSpan.none(RegionState.FIRST_YEAR)));

			assertEquals(OptionalInt.empty(), home.content().simulatedTo());
			assertTrue(!home.state().isDirty(), "a pass that ran nothing must not force a write-back");
			assertEquals(0, cache.flush());
			assertEquals(0, states.size());
		}
	}

	@Test
	void aPassThatRanYearsDirtiesTheRegionSoTheBaselineIsWrittenBack() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			LoadedRegion home = cache.install(RegionGenerator.generate(HOME, seedOf(HOME), SKELETON,
					new CatchUpSpan(RegionState.FIRST_YEAR, 42)));

			assertEquals(OptionalInt.of(42), home.content().simulatedTo());
			assertTrue(home.state().isDirty());
			assertEquals(1, cache.flush());
			assertEquals(42, states.baselineFor(HOME));
		}
	}

	@Test
	void aWorldClockThatWentBackwardsIsRefusedRatherThanRunBackwards() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			cache.install(RegionGenerator.generate(HOME, seedOf(HOME), SKELETON,
					new CatchUpSpan(RegionState.FIRST_YEAR, 500)));

			assertThrows(IllegalArgumentException.class, () -> cache.catchUpSpan(HOME, 400));
			assertThrows(IllegalArgumentException.class, () -> new CatchUpSpan(500, 400));
		}
	}

	/** The server-thread half: read the baseline, resolve the seed, hand both to a worker. */
	private GeneratedRegion generate(RegionGenerationPool pool, RegionCache cache, RegionPos pos,
			int currentYear) throws Exception {
		return pool.submit(pos, seedOf(pos), cache.catchUpSpan(pos, currentYear))
				.get(10, TimeUnit.SECONDS);
	}

	private void evictEverything(RegionCache cache, RegionGenerationPool pool) throws Exception {
		List<RegionPos> before = new ArrayList<>(cache.residentOrder());

		for (int i = 0; i < cache.capacity() + before.size(); i++) {
			RegionPos filler = new RegionPos(100 + i, 100);
			cache.install(generate(pool, cache, filler, 0));
		}

		for (RegionPos pos : before) {
			assertTrue(!cache.isResident(pos), pos + " survived eviction pressure");
		}
	}

	private static long seedOf(RegionPos pos) {
		return RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z());
	}
}
