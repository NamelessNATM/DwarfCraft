package com.dwarfcraft.sim.random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class RandomScopeTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	/**
	 * The reason this class exists: work done inside a scope must not move the stream outside it.
	 * If it did, adding one extra draw to region generation would silently re-roll everything the
	 * world stream produced afterwards.
	 */
	@Test
	void generatingARegionMidRunLeavesTheGlobalStreamUnchanged() {
		List<Integer> undisturbed;

		try (RandomScope world = RandomScope.root(WORLD_SEED, "world")) {
			undisturbed = draw(world.random(), 40);
		}

		List<Integer> interrupted = new ArrayList<>();

		try (RandomScope world = RandomScope.root(WORLD_SEED, "world")) {
			interrupted.addAll(draw(world.random(), 20));

			// A whole region is generated, at depth, drawing heavily.
			try (RandomScope region = world.push("region:3,-2")) {
				draw(region.random(), 5_000);

				try (RandomScope ore = region.push("ore:iron")) {
					draw(ore.random(), 5_000);
				}
			}

			interrupted.addAll(draw(world.random(), 20));
		}

		assertEquals(undisturbed, interrupted, "nested generation perturbed the world stream");
	}

	/** The converse: a child stream must not depend on how far its parent has been drawn. */
	@Test
	void childStreamsDoNotDependOnParentProgress() {
		List<Integer> early;
		List<Integer> late;

		try (RandomScope world = RandomScope.root(WORLD_SEED, "world");
				RandomScope region = world.push("region:3,-2")) {
			early = draw(region.random(), 20);
		}

		try (RandomScope world = RandomScope.root(WORLD_SEED, "world")) {
			draw(world.random(), 5_000);

			try (RandomScope region = world.push("region:3,-2")) {
				late = draw(region.random(), 20);
			}
		}

		assertEquals(early, late);
	}

	@Test
	void theSameProvenancePathAlwaysYieldsTheSameStream() {
		List<Integer> first;
		List<Integer> second;

		try (RandomScope world = RandomScope.root(WORLD_SEED, "world")) {
			try (RandomScope region = world.push("region:3,-2")) {
				first = draw(region.random(), 20);
			}

			// Regenerating the same region later in the same run reproduces it exactly.
			try (RandomScope region = world.push("region:3,-2")) {
				second = draw(region.random(), 20);
			}
		}

		assertEquals(first, second);
	}

	@Test
	void differentProvenanceYieldsDifferentStreams() {
		try (RandomScope world = RandomScope.root(WORLD_SEED, "world")) {
			List<Integer> here = drawFrom(world, "region:3,-2");
			List<Integer> there = drawFrom(world, "region:-2,3");
			List<Integer> otherTag = drawFrom(world, "weather");

			assertNotEquals(here, there, "neighbouring regions shared a stream");
			assertNotEquals(here, otherTag);
		}

		// Different world seeds, same path.
		List<Integer> otherWorld;

		try (RandomScope world = RandomScope.root(WORLD_SEED + 1, "world")) {
			otherWorld = drawFrom(world, "region:3,-2");
		}

		try (RandomScope world = RandomScope.root(WORLD_SEED, "world")) {
			assertNotEquals(drawFrom(world, "region:3,-2"), otherWorld);
		}
	}

	@Test
	void provenanceAndDepthAreReadable() {
		try (RandomScope world = RandomScope.root(WORLD_SEED, "world")) {
			assertEquals("world", world.path());
			assertEquals(0, world.depth());

			try (RandomScope region = world.push("region:3,-2");
					RandomScope ore = region.push("ore:iron")) {
				assertEquals("world/region:3,-2", region.path());
				assertEquals(1, region.depth());
				assertEquals("world/region:3,-2/ore:iron", ore.path());
				assertEquals("ore:iron", ore.tag());
				assertEquals(2, ore.depth());
			}
		}
	}

	@Test
	void scopesCloseInOrder() {
		RandomScope world = RandomScope.root(WORLD_SEED, "world");
		RandomScope region = world.push("region:3,-2");

		assertThrows(IllegalStateException.class, world::close, "closed a parent out of order");

		region.close();
		assertTrue(region.isClosed());
		assertFalse(world.isClosed());

		world.close();
		world.close(); // idempotent: unwinding twice is not an error
		assertTrue(world.isClosed());
	}

	@Test
	void aClosedScopeRefusesToHandOutStreams() {
		RandomScope world = RandomScope.root(WORLD_SEED, "world");
		RandomScope region = world.push("region:3,-2");
		region.close();

		assertThrows(IllegalStateException.class, region::random);
		assertThrows(IllegalStateException.class, () -> region.push("ore:iron"));

		world.close();
	}

	@Test
	void onlyOneChildMayBeOpenAtATime() {
		try (RandomScope world = RandomScope.root(WORLD_SEED, "world")) {
			RandomScope region = world.push("region:3,-2");
			assertThrows(IllegalStateException.class, () -> world.push("region:0,0"));

			region.close();
			world.push("region:0,0").close();
		}
	}

	@Test
	void malformedTagsAndRunawayNestingFailLoudly() {
		assertThrows(IllegalArgumentException.class, () -> RandomScope.root(WORLD_SEED, ""));
		assertThrows(IllegalArgumentException.class, () -> RandomScope.root(WORLD_SEED, null));

		try (RandomScope world = RandomScope.root(WORLD_SEED, "world")) {
			// A tag containing the separator would make "a/b" and a/b indistinguishable.
			assertThrows(IllegalArgumentException.class, () -> world.push("region/ore"));
		}

		RandomScope root = RandomScope.root(WORLD_SEED, "world");
		RandomScope deepest = root;

		for (int i = 0; i < RandomScope.MAX_DEPTH; i++) {
			deepest = deepest.push("level" + i);
		}

		RandomScope atLimit = deepest;
		assertEquals(RandomScope.MAX_DEPTH, atLimit.depth());
		assertThrows(IllegalStateException.class, () -> atLimit.push("toofar"));
	}

	private static List<Integer> drawFrom(RandomScope parent, String tag) {
		try (RandomScope scope = parent.push(tag)) {
			return draw(scope.random(), 20);
		}
	}

	private static List<Integer> draw(RandomSource random, int count) {
		List<Integer> values = new ArrayList<>(count);

		for (int i = 0; i < count; i++) {
			values.add(random.nextInt());
		}

		return values;
	}
}
