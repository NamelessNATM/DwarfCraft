package com.dwarfcraft.sim.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.seed.RegionSeeds;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

class HeadlessWorldTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	@Test
	void aWorldIsASeedAClockAndAGrid() {
		HeadlessWorld world = HeadlessWorld.create(WORLD_SEED, 2);

		assertEquals(WORLD_SEED, world.seed());
		assertEquals(0, world.clock().tick());
		assertEquals(25, world.regions().size());
		assertEquals(25, world.loadedRegions().size());

		HeadlessRegion region = world.region(-2, 1);
		assertEquals(RegionId.of(WORLD_SEED, -2, 1), region.id());
		assertEquals(RegionSeeds.derive(WORLD_SEED, -2, 1), region.seed());
		assertEquals("region:-2,1", region.tag());

		Set<Long> seeds = new HashSet<>();
		world.regions().forEach(r -> seeds.add(r.seed()));
		assertEquals(25, seeds.size(), "regions in one grid shared a seed");

		// The grid is a fixed extent, not a lazily growing map.
		assertThrows(IllegalArgumentException.class, () -> world.region(3, 0));
		assertThrows(IllegalArgumentException.class, () -> world.region(0, -3));
	}

	@Test
	void theCalendarAdvancesInDaysAndYears() {
		HeadlessWorld world = HeadlessWorld.create(WORLD_SEED);

		world.advanceDays(1);
		assertEquals(SimClock.TICKS_PER_DAY, world.clock().tick());
		assertEquals(0, world.clock().year());
		assertEquals(1, world.clock().dayOfYear());

		world.advanceDays(SimClock.DAYS_PER_MONTH * 2L + 3);
		assertEquals(60, world.clock().dayOfYear());
		assertEquals(2, world.clock().month());
		assertEquals(4, world.clock().dayOfMonth());

		world.advanceYears(3);
		assertEquals(3, world.clock().year());
		assertEquals(60, world.clock().dayOfYear(), "advancing whole years moved the date within the year");

		world.advanceTicks(500);
		assertEquals(500, world.clock().tickOfDay());
		assertEquals(3L * SimClock.DAYS_PER_YEAR + 60, world.clock().totalDays());

		assertThrows(IllegalArgumentException.class, () -> world.advanceYears(-1));
	}

	/** The done condition: construct a world, advance years, assert on what the systems built. */
	@Test
	void systemsRunOverYearsOfSimulatedTime() {
		HeadlessWorld world = HeadlessWorld.create(WORLD_SEED, 1);
		CountingSystem daily = new CountingSystem("growth", SimClock.TICKS_PER_DAY);
		world.addSystem(daily);

		world.advanceYears(10);

		for (HeadlessRegion region : world.regions()) {
			assertEquals(10 * SimClock.DAYS_PER_YEAR, daily.count(region),
					region + " did not tick once per day");
		}
	}

	@Test
	void unloadedRegionsFreezeAndDoNotCatchUpOnLoad() {
		HeadlessWorld world = HeadlessWorld.create(WORLD_SEED, 1);
		CountingSystem daily = new CountingSystem("growth", SimClock.TICKS_PER_DAY);
		world.addSystem(daily);

		HeadlessRegion frozen = world.region(0, 0);
		HeadlessRegion neighbour = world.region(1, 0);

		world.advanceDays(10);
		long beforeUnload = daily.count(frozen);
		assertTrue(beforeUnload > 0);

		assertTrue(world.unload(0, 0));
		assertFalse(frozen.isLoaded());
		world.advanceYears(5);

		assertEquals(beforeUnload, daily.count(frozen), "an unloaded region kept simulating");

		assertTrue(world.load(0, 0));
		world.advanceDays(10);

		// Ten days away is ten days of ticks lost, not deferred: the region resumes, it never
		// replays. Anything else would be a catch-up loop wearing a different hat.
		assertEquals(beforeUnload + 10, daily.count(frozen), "loading replayed missed ticks");
		assertEquals(daily.count(neighbour) - 5 * SimClock.DAYS_PER_YEAR, daily.count(frozen));
	}

	@Test
	void systemWorkIsStaggeredAcrossItsInterval() {
		HeadlessWorld world = HeadlessWorld.create(WORLD_SEED, 2);
		RecordingSystem hourly = new RecordingSystem("hourly", 1_000);
		world.addSystem(hourly);

		world.advanceDays(1);

		Map<Long, Integer> perTick = new HashMap<>();

		for (RecordingSystem.Call call : hourly.calls()) {
			perTick.merge(call.tick(), 1, Integer::sum);
		}

		assertTrue(perTick.size() > 1, "every region fired on the same tick");
		assertTrue(perTick.values().stream().allMatch(count -> count < 25),
				"one tick carried the whole grid: " + perTick);
	}

	@Test
	void tieredSystemsFireOnTheirOwnIntervalsInRegistrationOrder() {
		HeadlessWorld world = HeadlessWorld.create(WORLD_SEED, 0);
		CountingSystem fast = new CountingSystem("fast", 100);
		CountingSystem slow = new CountingSystem("slow", SimClock.TICKS_PER_DAY);
		world.addSystem(fast);
		world.addSystem(slow);

		world.advanceDays(2);

		HeadlessRegion region = world.region(0, 0);
		assertEquals(2 * SimClock.TICKS_PER_DAY / 100, fast.count(region));
		assertEquals(2, slow.count(region));

		assertThrows(IllegalArgumentException.class,
				() -> world.addSystem(new CountingSystem("never", 0)));
	}

	/** Same seed and same schedule, same call sequence — otherwise no sim bug is reproducible. */
	@Test
	void identicalWorldsProduceIdenticalCallSequences() {
		assertEquals(recordYear(WORLD_SEED), recordYear(WORLD_SEED));
		assertNotEquals(recordYear(WORLD_SEED), recordYear(WORLD_SEED + 1));
	}

	@Test
	void regionStreamsAreIndependentAndReproducible() {
		HeadlessWorld world = HeadlessWorld.create(WORLD_SEED, 1);

		List<Integer> first = draw(world.region(0, 0), "ore:iron");
		List<Integer> again = draw(world.region(0, 0), "ore:iron");
		List<Integer> neighbour = draw(world.region(1, 0), "ore:iron");
		List<Integer> otherFeature = draw(world.region(0, 0), "ore:gold");

		assertEquals(first, again, "regenerating a region gave different results");
		assertNotEquals(first, neighbour);
		assertNotEquals(first, otherFeature);

		// A different world is a different world even at the same coordinates.
		assertNotEquals(first, draw(HeadlessWorld.create(WORLD_SEED + 1, 1).region(0, 0), "ore:iron"));
	}

	private static List<RecordingSystem.Call> recordYear(long seed) {
		HeadlessWorld world = HeadlessWorld.create(seed, 1);
		RecordingSystem system = new RecordingSystem("weather", SimClock.TICKS_PER_DAY);
		world.addSystem(system);
		world.unload(1, 1);
		world.advanceYears(1);
		return system.calls();
	}

	private static List<Integer> draw(HeadlessRegion region, String tag) {
		try (RandomScope scope = region.openScope();
				RandomScope feature = scope.push(tag)) {
			List<Integer> values = new ArrayList<>(20);

			for (int i = 0; i < 20; i++) {
				values.add(feature.random().nextInt());
			}

			return values;
		}
	}

	private static class CountingSystem implements RegionSystem {
		private final String name;
		private final long interval;
		private final Map<RegionId, Long> counts = new HashMap<>();

		CountingSystem(String name, long interval) {
			this.name = name;
			this.interval = interval;
		}

		long count(HeadlessRegion region) {
			return counts.getOrDefault(region.id(), 0L);
		}

		@Override
		public String name() {
			return name;
		}

		@Override
		public long tickInterval() {
			return interval;
		}

		@Override
		public void tick(HeadlessRegion region, long tick) {
			counts.merge(region.id(), 1L, Long::sum);
		}
	}

	private static class RecordingSystem implements RegionSystem {
		record Call(long tick, String region) {
		}

		private final String name;
		private final long interval;
		private final List<Call> calls = new ArrayList<>();

		RecordingSystem(String name, long interval) {
			this.name = name;
			this.interval = interval;
		}

		List<Call> calls() {
			return List.copyOf(calls);
		}

		@Override
		public String name() {
			return name;
		}

		@Override
		public long tickInterval() {
			return interval;
		}

		@Override
		public void tick(HeadlessRegion region, long tick) {
			calls.add(new Call(tick, region.tag()));
		}
	}
}
