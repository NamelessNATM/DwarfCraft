package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

class RegionGenerationPoolTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	private static final CatchUpSpan NOTHING_OWED = CatchUpSpan.none(RegionState.FIRST_YEAR);

	@Test
	void neverRunsMoreWorkersAtOnceThanItWasBoundedTo() throws Exception {
		int workers = 2;
		int regions = 64;
		AtomicInteger running = new AtomicInteger();
		AtomicInteger peak = new AtomicInteger();

		try (RegionGenerationPool pool = new RegionGenerationPool(workers, (pos, seed, owed, tables) -> {
			int now = running.incrementAndGet();
			peak.accumulateAndGet(now, Math::max);

			try {
				Thread.sleep(2);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} finally {
				running.decrementAndGet();
			}

			return RegionGenerator.generate(pos, seed, SKELETON, owed);
		})) {
			await(submitAll(pool, regions));
		}

		assertTrue(peak.get() <= workers,
				"the pool ran " + peak.get() + " passes at once with a bound of " + workers);
		assertTrue(peak.get() > 1, "the pool never actually ran anything in parallel");
	}

	@Test
	void generationHappensOnItsOwnNamedThreadsNotTheCallers() throws Exception {
		Set<String> threads = ConcurrentHashMap.newKeySet();

		try (RegionGenerationPool pool = new RegionGenerationPool(2, (pos, seed, owed, tables) -> {
			threads.add(Thread.currentThread().getName());
			return RegionGenerator.generate(pos, seed, SKELETON, owed);
		})) {
			await(submitAll(pool, 32));
		}

		assertTrue(threads.size() <= 2, "more threads ran than the pool has: " + threads);
		assertTrue(!threads.contains(Thread.currentThread().getName()),
				"generation ran on the submitting thread; the server thread must never build a region");

		for (String thread : threads) {
			assertTrue(thread.startsWith("dwarfcraft-region-gen-"),
					"generation ran on an unnamed thread: " + thread + "; a stall in a profile has "
							+ "to be attributable to this mod");
		}
	}

	@Test
	void everyRegionComesBackWhateverOrderTheWorkersFinishIn() throws Exception {
		List<GeneratedRegion> parallel;

		try (RegionGenerationPool pool = new RegionGenerationPool(SKELETON, () -> RegionTables.NONE)) {
			assertTrue(pool.workerCount() >= 1);
			assertTrue(pool.workerCount() <= RegionGenerationPool.MAX_WORKERS);
			parallel = await(submitAll(pool, 49));
		}

		for (int i = 0; i < parallel.size(); i++) {
			RegionPos pos = positionOf(i);
			assertEquals(RegionGenerator.generate(pos, seedOf(pos), SKELETON, NOTHING_OWED), parallel.get(i),
					"a region built on a worker must equal the same region built inline");
		}
	}

	@Test
	void aRegionAlreadyInFlightIsNotGeneratedTwice() throws Exception {
		RegionPos pos = new RegionPos(3, 3);
		CountDownLatch release = new CountDownLatch(1);
		AtomicInteger passes = new AtomicInteger();

		try (RegionGenerationPool pool = new RegionGenerationPool(2, (queued, seed, owed, tables) -> {
			passes.incrementAndGet();

			try {
				release.await(5, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}

			return RegionGenerator.generate(queued, seed, SKELETON, owed);
		})) {
			CompletableFuture<GeneratedRegion> first = pool.submit(pos, seedOf(pos), NOTHING_OWED);
			CompletableFuture<GeneratedRegion> second = pool.submit(pos, seedOf(pos), NOTHING_OWED);

			assertSame(first, second, "two chunks either side of a border must cost one pass");
			assertTrue(pool.isGenerating(pos));
			assertEquals(1, pool.inFlightCount());

			release.countDown();
			first.get(5, TimeUnit.SECONDS);
		}

		assertEquals(1, passes.get());
	}

	@Test
	void aFinishedRegionLeavesNothingBehindAndCanBeGeneratedAgain() throws Exception {
		RegionPos pos = new RegionPos(-1, 4);

		try (RegionGenerationPool pool = new RegionGenerationPool(SKELETON, () -> RegionTables.NONE)) {
			GeneratedRegion first = pool.submit(pos, seedOf(pos), NOTHING_OWED).get(5, TimeUnit.SECONDS);

			// The in-flight entry is dropped on completion, so a region re-entered after eviction
			// generates again rather than being served a stale future (§S6.3).
			assertEquals(0, awaitEmpty(pool));
			assertTrue(!pool.isGenerating(pos));
			assertEquals(first, pool.submit(pos, seedOf(pos), NOTHING_OWED).get(5, TimeUnit.SECONDS));
		}
	}

	@Test
	void closingAbandonsUnfinishedWorkRatherThanWaitingForIt() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		RegionPos pos = new RegionPos(2, 2);
		CompletableFuture<GeneratedRegion> future;

		try (RegionGenerationPool pool = new RegionGenerationPool(1, (queued, seed, owed, tables) -> {
			try {
				blocked.await(5, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				// Whichever gets there first — the cancel or the interrupt — the caller must end up
				// with a future that is done and throws, never one that quietly waits forever.
				throw new IllegalStateException("abandoned", e);
			}

			return RegionGenerator.generate(queued, seed, SKELETON, owed);
		})) {
			future = pool.submit(pos, seedOf(pos), NOTHING_OWED);
			assertTrue(pool.isGenerating(pos));
		}

		assertTrue(future.isDone(), "close must not leave a caller waiting on a region forever");
		assertThrows(Exception.class, future::get);
		assertEquals(0, awaitPoolShutdown(), "worker threads must not outlive the pool");
	}

	@Test
	void aFailingPassSurfacesOnTheFutureRatherThanBeingSwallowed() {
		try (RegionGenerationPool pool = new RegionGenerationPool(1, (pos, seed, owed, tables) -> {
			throw new IllegalStateException("generation blew up");
		})) {
			RegionPos pos = new RegionPos(0, 0);
			ExecutionException failure = assertThrows(ExecutionException.class,
					() -> pool.submit(pos, seedOf(pos), NOTHING_OWED).get(5, TimeUnit.SECONDS));

			assertEquals("generation blew up", failure.getCause().getMessage());
			assertTrue(!pool.isGenerating(pos), "a failed region must not stay in flight forever");
		}
	}

	@Test
	void aPoolCannotBeBuiltWiderThanTheBound() {
		assertThrows(IllegalArgumentException.class,
				() -> new RegionGenerationPool(RegionGenerationPool.MAX_WORKERS + 1, (pos, seed, owed, tables) -> null));
		assertThrows(IllegalArgumentException.class,
				() -> new RegionGenerationPool(0, (pos, seed, owed, tables) -> null));
	}

	private static List<CompletableFuture<GeneratedRegion>> submitAll(RegionGenerationPool pool, int count) {
		List<CompletableFuture<GeneratedRegion>> futures = new ArrayList<>(count);

		for (int i = 0; i < count; i++) {
			RegionPos pos = positionOf(i);
			futures.add(pool.submit(pos, seedOf(pos), NOTHING_OWED));
		}

		return futures;
	}

	private static List<GeneratedRegion> await(List<CompletableFuture<GeneratedRegion>> futures)
			throws Exception {
		List<GeneratedRegion> regions = new ArrayList<>(futures.size());

		for (CompletableFuture<GeneratedRegion> future : futures) {
			regions.add(future.get(10, TimeUnit.SECONDS));
		}

		return regions;
	}

	/** Region i of a 7x7 block of the world, so the same index always means the same region. */
	private static RegionPos positionOf(int i) {
		return new RegionPos(i % 7 - 3, i / 7 - 3);
	}

	private static long seedOf(RegionPos pos) {
		return RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z());
	}

	/**
	 * Regions leave the in-flight map from the completing worker's thread, so the count trails the
	 * future by a moment. Poll rather than sample: the assertion is that the entry goes, not that it
	 * has already gone by the time {@code get} returns.
	 */
	private static int awaitEmpty(RegionGenerationPool pool) throws InterruptedException {
		for (int attempt = 0; attempt < 50 && pool.inFlightCount() != 0; attempt++) {
			Thread.sleep(20);
		}

		return pool.inFlightCount();
	}

	/** How many generation threads are still alive; they are daemons but must still be stopped. */
	private static long awaitPoolShutdown() throws InterruptedException {
		for (int attempt = 0; attempt < 50; attempt++) {
			long alive = Thread.getAllStackTraces().keySet().stream()
					.filter(thread -> thread.getName().startsWith("dwarfcraft-region-gen-"))
					.filter(Thread::isAlive)
					.count();

			if (alive == 0) {
				return 0;
			}

			Thread.sleep(20);
		}

		return Thread.getAllStackTraces().keySet().stream()
				.filter(thread -> thread.getName().startsWith("dwarfcraft-region-gen-"))
				.filter(Thread::isAlive)
				.count();
	}
}
