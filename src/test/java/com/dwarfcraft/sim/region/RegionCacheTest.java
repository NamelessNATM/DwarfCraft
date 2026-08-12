package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicReference;

class RegionCacheTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	private static final RegionPos HOME = new RegionPos(0, 0);

	private final RegionStateData states = new RegionStateData();

	/**
	 * The first done criterion: generated, modified, evicted, re-entered with the modification
	 * intact.
	 */
	@Test
	void aModifiedRegionSurvivesEvictionAndComesBackWhereItLeftOff() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			LoadedRegion home = cache.install(generate(HOME));
			home.state().markSimulated(317);

			assertTrue(home.state().isDirty());

			evictEverything(cache);

			assertTrue(home.isEvicted());
			assertTrue(states.contains(HOME), "a dirty region was dropped without being written back");

			LoadedRegion reentered = cache.install(generate(HOME));

			assertNotSame(home, reentered);
			assertEquals(OptionalInt.of(317), reentered.state().lastSimulatedYear());
			assertTrue(!reentered.state().isDirty(), "a region read back from the save starts clean");
		}
	}

	/**
	 * The second: an untouched region is dropped, re-derived, and both the region and the save are
	 * exactly what they were.
	 */
	@Test
	void anUnmodifiedRegionRoundTripsIdentically() {
		CompoundTag before = save();

		try (RegionCache cache = new RegionCache(states, 4)) {
			GeneratedRegion derived = generate(HOME);
			LoadedRegion home = cache.install(derived);

			evictEverything(cache);

			assertTrue(!states.contains(HOME), "a clean region wrote itself into the save");
			assertEquals(before, save(), "dropping a clean region changed the save");

			LoadedRegion reentered = cache.install(generate(HOME));

			assertEquals(derived, reentered.content(), "the re-derived region is not the one dropped");
			assertEquals(OptionalInt.empty(), reentered.state().lastSimulatedYear());
			assertTrue(!reentered.state().isDirty());
			assertTrue(home.isEvicted());
		}

		assertEquals(before, save(), "a clean round trip left something in the save");
		assertEquals(0, states.size());
	}

	@Test
	void theResidentSetNeverGrowsPastItsBound() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			for (int i = 0; i < 40; i++) {
				cache.install(generate(new RegionPos(i, 0)));
				assertTrue(cache.residentCount() <= 4,
						"the cache held " + cache.residentCount() + " regions with a bound of 4");
			}

			assertEquals(4, cache.residentCount());
		}
	}

	@Test
	void theRegionDroppedIsTheOneNobodyHasTouched() {
		try (RegionCache cache = new RegionCache(states, 3)) {
			LoadedRegion first = cache.install(generate(new RegionPos(0, 0)));
			cache.install(generate(new RegionPos(1, 0)));
			cache.install(generate(new RegionPos(2, 0)));

			// Reading a region is use: the one that has been idle longest goes, not the oldest.
			cache.resident(new RegionPos(0, 0)).orElseThrow();
			cache.install(generate(new RegionPos(3, 0)));

			assertTrue(!first.isEvicted(), "the least recently used region was not the one dropped");
			assertTrue(!cache.isResident(new RegionPos(1, 0)));
			assertEquals(List.of(new RegionPos(2, 0), new RegionPos(0, 0), new RegionPos(3, 0)),
					cache.residentOrder());
		}
	}

	@Test
	void aStaleHandleSaysSoInsteadOfAnsweringFromNowhere() {
		LoadedRegion home;

		try (RegionCache cache = new RegionCache(states, 2)) {
			home = cache.install(generate(HOME));
			evictEverything(cache);
		}

		assertTrue(home.isEvicted());
		assertThrows(IllegalStateException.class, home::content);
		assertThrows(IllegalStateException.class, home::state);
	}

	@Test
	void thereIsNoWayToFreeARegionWithoutInstallingAnother() {
		// §S6.3: destroy-and-rebuild is one operation. A public free/evict/release would be the
		// other half of the pair that admits use-after-free, so there must not be one.
		for (var method : RegionCache.class.getDeclaredMethods()) {
			if (!java.lang.reflect.Modifier.isPublic(method.getModifiers())) {
				continue;
			}

			String name = method.getName();

			assertTrue(!name.equals("evict") && !name.equals("free") && !name.equals("release")
							&& !name.equals("drop") && !name.equals("remove") && !name.equals("clear"),
					"RegionCache." + name + " frees a region outside the allocate path");
		}
	}

	@Test
	void savingWritesDirtyRegionsBackWithoutDroppingThem() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			LoadedRegion home = cache.install(generate(HOME));
			cache.install(generate(new RegionPos(1, 1)));
			home.state().markSimulated(50);

			assertEquals(1, cache.flush(), "only the dirty region should have been written");
			assertTrue(!home.isEvicted(), "a save must not evict what is being played in");
			assertTrue(!home.state().isDirty());
			assertEquals(1, states.size());
			assertEquals(0, cache.flush(), "a second save rewrote a region nothing had touched");
		}
	}

	@Test
	void closingWritesEverythingDirtyBackBeforeDroppingIt() {
		LoadedRegion home;

		try (RegionCache cache = new RegionCache(states, 4)) {
			home = cache.install(generate(HOME));
			home.state().markSimulated(900);
		}

		assertTrue(home.isEvicted());
		assertEquals(OptionalInt.of(900), states.load(HOME).orElseThrow().lastSimulatedYear());
	}

	@Test
	void installingAResidentRegionKeepsTheStateItAlreadyHas() {
		try (RegionCache cache = new RegionCache(states, 4)) {
			LoadedRegion home = cache.install(generate(HOME));
			home.state().markSimulated(12);

			assertSame(home, cache.install(generate(HOME)),
					"re-installing a resident region replaced it and threw away live state");
			assertEquals(OptionalInt.of(12), home.state().lastSimulatedYear());
			assertTrue(home.state().isDirty());
		}
	}

	@Test
	void residencyChangesOnlyOnTheOwningThread() throws Exception {
		try (RegionCache cache = new RegionCache(states, 4)) {
			AtomicReference<Throwable> thrown = new AtomicReference<>();
			Thread worker = new Thread(() -> {
				try {
					cache.install(generate(HOME));
				} catch (Throwable e) {
					thrown.set(e);
				}
			}, "dwarfcraft-region-gen-99");

			worker.start();
			worker.join();

			assertTrue(thrown.get() instanceof IllegalStateException,
					"a worker changed the resident set, got " + thrown.get());
			assertEquals(0, cache.residentCount());
		}
	}

	@Test
	void aCacheThatHoldsNothingIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new RegionCache(states, 0));
	}

	/** Installs enough unrelated regions to push everything already resident out. */
	private void evictEverything(RegionCache cache) {
		List<RegionPos> before = new ArrayList<>(cache.residentOrder());

		for (int i = 0; i < cache.capacity() + before.size(); i++) {
			RegionPos filler = new RegionPos(100 + i, 100);

			if (!before.contains(filler)) {
				cache.install(generate(filler));
			}
		}

		for (RegionPos pos : before) {
			assertTrue(!cache.isResident(pos), pos + " survived eviction pressure");
		}
	}

	private CompoundTag save() {
		return (CompoundTag) RegionStateData.CODEC.encodeStart(NbtOps.INSTANCE, states).getOrThrow();
	}

	private static GeneratedRegion generate(RegionPos pos) {
		return RegionGenerator.generate(pos, RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()), SKELETON,
				CatchUpSpan.none(RegionState.FIRST_YEAR));
	}
}
