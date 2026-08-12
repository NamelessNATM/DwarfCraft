package com.dwarfcraft.sim.id;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

class SimIdTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionId REGION = RegionId.of(SEED, -3, 42);

	@Test
	void independentWorkersDeriveIdenticalIdsWithNoSharedCounter() throws Exception {
		int workers = 8;
		int perWorker = 500;

		// Each worker rebuilds the region id from world coordinates and mints the same ordinals.
		// Nothing is passed between them: agreement can only come from the derivation itself.
		Callable<List<UUID>> job = () -> {
			RegionId region = RegionId.of(SEED, -3, 42);
			List<UUID> ids = new ArrayList<>(perWorker * 4);

			for (int ordinal = 0; ordinal < perWorker; ordinal++) {
				ids.add(FigureId.of(region, ordinal).uuid());
				ids.add(SiteId.of(region, ordinal).uuid());
				ids.add(WorkId.of(region, ordinal).uuid());
				ids.add(EventId.of(region, ordinal).uuid());
			}

			return ids;
		};

		List<List<UUID>> results = new ArrayList<>();

		try (ExecutorService pool = Executors.newFixedThreadPool(workers)) {
			List<Future<List<UUID>>> futures = new ArrayList<>();

			for (int i = 0; i < workers; i++) {
				futures.add(pool.submit(job));
			}

			for (Future<List<UUID>> future : futures) {
				results.add(future.get());
			}
		}

		for (List<UUID> result : results) {
			assertEquals(results.getFirst(), result, "workers disagreed on derived ids");
		}

		Set<UUID> distinct = new HashSet<>(results.getFirst());
		assertEquals(results.getFirst().size(), distinct.size(), "derivation collided within a region");
	}

	@Test
	void kindsWithTheSameOrdinalDoNotCollide() {
		for (long ordinal = 0; ordinal < 128; ordinal++) {
			Set<UUID> kinds = Set.of(
					FigureId.of(REGION, ordinal).uuid(),
					SiteId.of(REGION, ordinal).uuid(),
					WorkId.of(REGION, ordinal).uuid(),
					EventId.of(REGION, ordinal).uuid());
			assertEquals(4, kinds.size(), "kinds collided at ordinal " + ordinal);
		}
	}

	@Test
	void regionsAreNamedByWorldPosition() {
		assertEquals(RegionId.of(SEED, -3, 42), RegionId.of(SEED, -3, 42));
		assertNotEquals(RegionId.of(SEED, -3, 42), RegionId.of(SEED, 42, -3));
		assertNotEquals(RegionId.of(SEED, -3, 42), RegionId.of(SEED + 1, -3, 42));
	}

	@Test
	void ordinalsInDifferentRegionsDoNotCollide() {
		RegionId other = RegionId.of(SEED, 0, 0);
		assertNotEquals(FigureId.of(REGION, 1), FigureId.of(other, 1));
	}

	/**
	 * Pins the derivation. These values live in every save that contains an id — if this test
	 * fails, the change is a save migration, not a refactor.
	 */
	@Test
	void derivationIsPinnedToTheSchemeVersion() {
		assertEquals("dwarfcraft:simid:1", SimIds.SCHEME);
		assertEquals("44c03b05-8b04-85ed-95ab-2382d237939b", REGION.uuid().toString());
		assertEquals("03210bc6-5a8a-8a98-99dc-524f83ae9111", FigureId.of(REGION, 0).uuid().toString());
		assertEquals("0726eaa2-35b6-8fd6-89f0-06fb5158c2ec", FigureId.of(REGION, 1).uuid().toString());
		assertEquals("b29e9860-f19a-81c2-b40b-b2403f342fcb", SiteId.of(REGION, 0).uuid().toString());
		assertEquals("5eea6339-2b53-8747-a4b0-7ab8ad3d217b", WorkId.of(REGION, 7).uuid().toString());
		assertEquals("e483dd4c-ec93-8deb-9243-25d483ffa239", EventId.of(REGION, 9007199254740993L).uuid().toString());
	}

	@Test
	void derivedIdsAreWellFormedAndNeverNil() {
		List<SimId> ids = List.of(
				REGION,
				FigureId.of(REGION, 0),
				SiteId.of(REGION, 0),
				WorkId.of(REGION, 0),
				EventId.of(REGION, 0));

		for (SimId id : ids) {
			assertEquals(8, id.uuid().version(), id + " is not a version 8 uuid");
			assertEquals(2, id.uuid().variant(), id + " is not an IETF variant uuid");
			assertNotEquals(new UUID(0, 0), id.uuid());
			assertTrue(id.display().startsWith(id.kind().prefix() + ":"), id.display());
		}
	}

	@Test
	void invalidInputsFailLoudly() {
		assertThrows(IllegalArgumentException.class, () -> FigureId.of(REGION, -1));
		assertThrows(IllegalArgumentException.class, () -> FigureId.of(null, 0));
		assertThrows(NullPointerException.class, () -> FigureId.fromUuid(null));
	}
}
