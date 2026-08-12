package com.dwarfcraft.sim.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.DataResult;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

class RegionSeedTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	@Test
	void independentWorkersDeriveIdenticalSeeds() throws Exception {
		int workers = 8;

		Callable<List<Long>> job = () -> {
			List<Long> seeds = new ArrayList<>();

			for (int x = -20; x < 20; x++) {
				for (int z = -20; z < 20; z++) {
					seeds.add(RegionSeeds.derive(WORLD_SEED, x, z));
				}
			}

			return seeds;
		};

		List<List<Long>> results = new ArrayList<>();

		try (ExecutorService pool = Executors.newFixedThreadPool(workers)) {
			List<Future<List<Long>>> futures = new ArrayList<>();

			for (int i = 0; i < workers; i++) {
				futures.add(pool.submit(job));
			}

			for (Future<List<Long>> future : futures) {
				results.add(future.get());
			}
		}

		for (List<Long> result : results) {
			assertEquals(results.getFirst(), result, "workers disagreed on derived seeds");
		}

		Set<Long> distinct = new HashSet<>(results.getFirst());
		assertEquals(results.getFirst().size(), distinct.size(), "derivation collided across a 40x40 area");
	}

	@Test
	void positionAndWorldSeedBothMatter() {
		assertNotEquals(RegionSeeds.derive(WORLD_SEED, -3, 42), RegionSeeds.derive(WORLD_SEED, 42, -3));
		assertNotEquals(RegionSeeds.derive(WORLD_SEED, 0, 0), RegionSeeds.derive(WORLD_SEED + 1, 0, 0));
	}

	/** Pins the derivation: a change here re-rolls every unpinned region in every existing save. */
	@Test
	void derivationIsPinnedToTheSchemeVersion() {
		assertEquals("dwarfcraft:regionseed:1", RegionSeeds.SCHEME);
		assertEquals(-1770515328026436325L, RegionSeeds.derive(WORLD_SEED, 0, 0));
		assertEquals(-5488331613427866295L, RegionSeeds.derive(WORLD_SEED, -3, 42));
		assertEquals(7479902163515003859L, RegionSeeds.derive(WORLD_SEED, 42, -3));
		assertEquals(7797275829693580742L, RegionSeeds.derive(WORLD_SEED, Integer.MIN_VALUE, Integer.MAX_VALUE));
	}

	@Test
	void emptyOverrideMapCostsZeroStorage() {
		RegionSeedData data = new RegionSeedData();

		// Nothing was pinned, so nothing asked for a save: SavedDataStorage only writes dirty data.
		assertFalse(data.isDirty(), "an untouched override map must not schedule a write");
		assertEquals(0, data.pinCount());

		CompoundTag encoded = encode(data);
		assertFalse(encoded.contains("overrides"), "empty map must not emit a field, got " + encoded);
		assertEquals(Set.of("dataVersion"), encoded.keySet());
	}

	@Test
	void pinnedRegionSurvivesRoundTrip() {
		RegionSeedData data = new RegionSeedData();
		data.pin(-3, 42, 777L);
		data.pin(Integer.MIN_VALUE, Integer.MAX_VALUE, -1L);

		assertTrue(data.isDirty(), "pinning must schedule a write");

		RegionSeedData loaded = decode(encode(data));

		assertEquals(2, loaded.pinCount());
		assertEquals(OptionalLong.of(777L), loaded.pinnedSeed(-3, 42));
		assertEquals(777L, loaded.seedFor(WORLD_SEED, -3, 42));
		assertEquals(OptionalLong.of(-1L), loaded.pinnedSeed(Integer.MIN_VALUE, Integer.MAX_VALUE));

		// Neighbours of a pinned region are untouched and still derive.
		assertFalse(loaded.isPinned(-3, 43));
		assertEquals(RegionSeeds.derive(WORLD_SEED, -3, 43), loaded.seedFor(WORLD_SEED, -3, 43));

		// A reloaded map re-encodes to the same bytes, so an idle save does not rewrite the file.
		assertEquals(encode(data), encode(loaded));
	}

	@Test
	void encodingDoesNotDependOnPinOrder() {
		RegionSeedData ascending = new RegionSeedData();
		ascending.pin(-5, 0, 1L);
		ascending.pin(0, -5, 2L);
		ascending.pin(7, 7, 3L);

		RegionSeedData descending = new RegionSeedData();
		descending.pin(7, 7, 3L);
		descending.pin(0, -5, 2L);
		descending.pin(-5, 0, 1L);

		assertEquals(encode(ascending), encode(descending));
	}

	@Test
	void pinOverridesDerivationAndUnpinRestoresIt() {
		RegionSeedData data = new RegionSeedData();
		long derived = RegionSeeds.derive(WORLD_SEED, 4, 4);

		assertEquals(derived, data.seedFor(WORLD_SEED, 4, 4));

		data.pin(4, 4, derived + 1);
		assertEquals(derived + 1, data.seedFor(WORLD_SEED, 4, 4));

		assertTrue(data.unpin(4, 4));
		assertFalse(data.unpin(4, 4));
		assertEquals(derived, data.seedFor(WORLD_SEED, 4, 4));
		assertEquals(0, data.pinCount());
	}

	@Test
	void ambiguousOrUnknownSavesAreRejected() {
		CompoundTag duplicated = encode(new RegionSeedData());
		duplicated.put("overrides", encodedPins(new RegionSeedData.Pin(1, 1, 5L), new RegionSeedData.Pin(1, 1, 6L)));
		assertTrue(RegionSeedData.CODEC.parse(NbtOps.INSTANCE, duplicated).isError(),
				"two pins for one region must not load silently");

		CompoundTag fromTheFuture = encode(new RegionSeedData());
		fromTheFuture.putInt("dataVersion", RegionSeedData.DATA_VERSION + 1);
		assertTrue(RegionSeedData.CODEC.parse(NbtOps.INSTANCE, fromTheFuture).isError(),
				"an unmigratable version must not load silently");
	}

	private static ListTag encodedPins(RegionSeedData.Pin... pins) {
		ListTag list = new ListTag();

		for (RegionSeedData.Pin pin : pins) {
			CompoundTag entry = new CompoundTag();
			entry.putInt("x", pin.x());
			entry.putInt("z", pin.z());
			entry.putLong("seed", pin.seed());
			list.add(entry);
		}

		return list;
	}

	private static CompoundTag encode(RegionSeedData data) {
		return (CompoundTag) RegionSeedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}

	private static RegionSeedData decode(CompoundTag tag) {
		DataResult<RegionSeedData> result = RegionSeedData.CODEC.parse(NbtOps.INSTANCE, tag);
		return result.getOrThrow();
	}
}
