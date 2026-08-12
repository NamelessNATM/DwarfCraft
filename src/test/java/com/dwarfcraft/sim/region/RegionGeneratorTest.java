package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

class RegionGeneratorTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	private static final RegionPos POS = new RegionPos(1, -2);

	@Test
	void aGeneratedRegionCarriesTheIdDerivedFromItsPosition() {
		GeneratedRegion region = generate(POS);

		assertEquals(POS, region.pos());
		assertEquals(POS.id(WORLD_SEED), region.id());
		assertEquals(SKELETON.isCivilized(POS), region.civilized());
	}

	@Test
	void generationIsAPureFunctionOfPositionSeedAndSkeleton() {
		assertEquals(generate(POS), generate(POS));
		assertNotEquals(generate(POS), generate(new RegionPos(2, -2)));
	}

	@Test
	void workersGeneratingTheSameRegionAgreeWithoutTalkingToEachOther() throws Exception {
		int workers = 8;
		Callable<GeneratedRegion> job = () -> generate(POS);
		List<GeneratedRegion> results = new ArrayList<>();

		try (ExecutorService pool = Executors.newFixedThreadPool(workers)) {
			List<Future<GeneratedRegion>> futures = new ArrayList<>();

			for (int i = 0; i < workers; i++) {
				futures.add(pool.submit(job));
			}

			for (Future<GeneratedRegion> future : futures) {
				results.add(future.get());
			}
		}

		for (GeneratedRegion result : results) {
			assertEquals(results.getFirst(), result, "a region must not depend on which worker built it");
		}
	}

	@Test
	void generatingARegionLeavesEveryOtherStreamWhereItWas() {
		// The whole point of §S5.3: walking into a region mid-session must not re-roll anything
		// else. Draws taken outside are compared across a generation pass that takes its own.
		long unrelatedSeed = 99;
		List<Integer> before = draws(unrelatedSeed);

		for (int x = -2; x <= 2; x++) {
			generate(new RegionPos(x, 3));
		}

		assertEquals(before, draws(unrelatedSeed));
	}

	@Test
	void regionsOutsideTheCivilizedExtentAreGeneratedAsOrdinaryMinecraft() {
		RegionPos frontier = new RegionPos(64, 64);

		assertTrue(!SKELETON.isCivilized(frontier));
		assertTrue(!generate(frontier).civilized());
		assertTrue(generate(frontier).figures().isEmpty());
	}

	@Test
	void idsAreAllocatedFromLocalOrdinalsWithNoSharedCounter() {
		RegionScratch first = scratch(POS);
		RegionScratch second = scratch(POS);
		Set<String> distinct = new HashSet<>();

		for (int i = 0; i < 100; i++) {
			FigureId figure = first.nextFigureId();
			SiteId site = first.nextSiteId();

			assertEquals(figure, second.nextFigureId());
			assertEquals(site, second.nextSiteId());
			assertEquals(FigureId.of(POS.id(WORLD_SEED), i), figure);

			distinct.add(figure.uuid().toString());
			distinct.add(site.uuid().toString());
		}

		assertEquals(200, distinct.size(), "ids of different kinds must never collide");
	}

	@Test
	void aScratchBufferRefusesToBeTouchedByAnotherThread() throws Exception {
		RegionScratch scratch = scratch(POS);
		AtomicReference<Throwable> thrown = new AtomicReference<>();

		Thread intruder = new Thread(() -> {
			try {
				scratch.nextFigureId();
			} catch (Throwable e) {
				thrown.set(e);
			}
		}, "intruder");

		intruder.start();
		intruder.join();

		assertTrue(thrown.get() instanceof IllegalStateException,
				"a second thread must not be able to write another worker's buffer, got " + thrown.get());
	}

	@Test
	void aFrozenBufferCannotBeWrittenAgain() {
		RegionScratch scratch = scratch(POS);
		scratch.nextFigureId();
		scratch.freeze();

		assertTrue(scratch.isFrozen());
		assertThrows(IllegalStateException.class, scratch::nextFigureId);
		assertThrows(IllegalStateException.class, scratch::freeze);
	}

	@Test
	void aGeneratorPassCannotReachAnythingGlobal() {
		// §S4.5's parallel half only holds if a worker has nothing shared to touch, and the
		// signatures are the enforcement: a Level, a ledger or a RegionStorage parameter anywhere
		// in here would hand a worker something it could read mid-change or write behind a lock
		// nobody takes.
		// RegionTables is on the list for the same reason Skeleton is: it is a deeply immutable
		// snapshot of datapack content, resolved on the server thread and handed over. The loaders
		// it was read from are exactly what a worker may not have.
		Set<Class<?>> allowed = Set.of(RegionPos.class, long.class, Skeleton.class,
				RandomScope.class, RegionScratch.class, CatchUpSpan.class, AnnualPass.class,
				RegionTables.class);

		for (Method method : RegionGenerator.class.getDeclaredMethods()) {
			for (Class<?> parameter : method.getParameterTypes()) {
				assertTrue(allowed.contains(parameter),
						"RegionGenerator." + method.getName() + " takes " + parameter.getSimpleName()
								+ "; a worker must not be handed anything mutable or global");
			}
		}
	}

	private static GeneratedRegion generate(RegionPos pos) {
		return RegionGenerator.generate(pos, RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()), SKELETON,
				CatchUpSpan.none(RegionState.FIRST_YEAR));
	}

	private static RegionScratch scratch(RegionPos pos) {
		return new RegionScratch(pos, pos.id(WORLD_SEED), SKELETON.isCivilized(pos));
	}

	/** Ten draws from a stream that has nothing to do with region generation. */
	private static List<Integer> draws(long seed) {
		List<Integer> values = new ArrayList<>();

		try (RandomScope scope = RandomScope.root(seed, "unrelated")) {
			for (int i = 0; i < 10; i++) {
				values.add(scope.random().nextInt(1_000_000));
			}
		}

		return values;
	}
}
