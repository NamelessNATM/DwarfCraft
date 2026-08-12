package com.dwarfcraft.sim.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.registry.ModLootTables;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.LoadedRegion;
import com.dwarfcraft.sim.region.RegionCache;
import com.dwarfcraft.sim.region.RegionGenerator;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.region.RegionStateData;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.sizing.WorldShape;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

class ContainerLootTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	private static final RegionPos HOME = new RegionPos(0, 0);

	/** A handful of containers scattered through the region a realisation pass would fill. */
	private static final List<BlockPos> CONTAINERS = List.of(
			new BlockPos(37, -19, 204),
			new BlockPos(38, -19, 204),
			new BlockPos(37, -19, 205),
			new BlockPos(120, 62, 8),
			new BlockPos(-4, 3, -511));

	/**
	 * <b>Done criterion two.</b> A region is generated, its containers are assigned tables, the
	 * region is evicted and re-derived — and every container is assigned exactly the same table and
	 * the same seed as before.
	 *
	 * <p>This is what lets a chest be a derived thing rather than a stored one: the assignment is a
	 * function of the region seed and the block position, both of which survive eviction by not
	 * being state at all (§S5.1).
	 */
	@Test
	void reDerivingARegionProducesTheIdenticalTableForEveryContainer() {
		RegionStateData states = new RegionStateData();
		List<LootPlacement> first;
		List<LootPlacement> second;

		try (RegionCache cache = new RegionCache(states, 4)) {
			LoadedRegion home = cache.install(generate(HOME));
			first = placeAll(seedOf(HOME));

			evict(cache, HOME);
			assertTrue(home.isEvicted());

			cache.install(generate(HOME));
			second = placeAll(seedOf(HOME));
		}

		assertEquals(first, second, "a re-derived region assigned different loot than the pass "
				+ "that first placed it");

		for (LootPlacement placement : first) {
			assertEquals(ModLootTables.DWARVEN_RUIN_CHEST, placement.table());
		}
	}

	/**
	 * <b>Done criterion one.</b> Placing loot writes no simulation state: not the region, not the
	 * write-back store, not a ledger. An unopened chest is therefore free — it costs nothing on
	 * disk and cannot keep a region from being dropped and re-derived.
	 */
	@Test
	void assigningTablesToAnUnopenedChestDirtiesNothing() {
		RegionStateData states = new RegionStateData();
		FigureLedgerData figures = new FigureLedgerData();
		ContentLedgerData works = new ContentLedgerData();

		Tag figuresBefore = encode(figures);
		Tag worksBefore = encode(works);

		try (RegionCache cache = new RegionCache(states, 4)) {
			LoadedRegion home = cache.install(generate(HOME));

			placeAll(seedOf(HOME));

			assertFalse(home.state().isDirty(),
					"assigning a loot table dirtied the region; an unopened chest is not state");
			assertEquals(0, cache.flush(), "a region with freshly placed loot was written back");
		}

		assertEquals(0, states.size(), "loot placement wrote a region into the save");
		assertEquals(figuresBefore, encode(figures), "loot placement touched the figure ledger");
		assertEquals(worksBefore, encode(works), "loot placement touched the work ledger");
	}

	/**
	 * The structural half of the same claim, so it cannot rot: the derivation holds no state and
	 * can reach none. A field here would be the first way for an unopened chest to start costing
	 * something.
	 */
	@Test
	void theDerivationHoldsNothingItCouldDirty() {
		for (Field field : ContainerLoot.class.getDeclaredFields()) {
			assertTrue(Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers()),
					"ContainerLoot." + field.getName() + " is mutable state on a pure derivation");
		}

		for (var method : ContainerLoot.class.getDeclaredMethods()) {
			assertTrue(Modifier.isStatic(method.getModifiers()),
					"ContainerLoot." + method.getName() + " is an instance method on a pure derivation");
		}
	}

	/** Two chests, two streams. A shared seed would make every chest in a region roll alike. */
	@Test
	void everyContainerGetsItsOwnSeed() {
		Set<Long> seeds = new HashSet<>();

		for (BlockPos pos : CONTAINERS) {
			seeds.add(ContainerLoot.derive(seedOf(HOME), pos, ModLootTables.DWARVEN_RUIN_CHEST).seed());
		}

		assertEquals(CONTAINERS.size(), seeds.size(), "two containers share a loot seed");
	}

	/** And the same chest in two worlds is not the same chest. */
	@Test
	void theSamePositionInADifferentRegionRollsDifferently() {
		BlockPos pos = CONTAINERS.getFirst();

		long here = ContainerLoot.derive(seedOf(HOME), pos, ModLootTables.DWARVEN_RUIN_CHEST).seed();
		long there = ContainerLoot.derive(seedOf(new RegionPos(4, -7)), pos,
				ModLootTables.DWARVEN_RUIN_CHEST).seed();

		assertTrue(here != there, "two regions handed the same position the same loot seed");
	}

	/** The table travels with the placement; deriving does not silently pick one. */
	@Test
	void thePlacementCarriesTheTableItWasAskedFor() {
		LootPlacement placement = ContainerLoot.derive(seedOf(HOME), CONTAINERS.getFirst(),
				ModLootTables.DWARVEN_RUIN_CHEST);

		assertEquals(ModLootTables.DWARVEN_RUIN_CHEST, placement.table());
		assertThrows(NullPointerException.class,
				() -> ContainerLoot.derive(seedOf(HOME), CONTAINERS.getFirst(), null));
		assertThrows(NullPointerException.class,
				() -> ContainerLoot.derive(seedOf(HOME), null, ModLootTables.DWARVEN_RUIN_CHEST));
	}

	/**
	 * A placement pointing at a table nobody shipped is the quietest failure available: vanilla
	 * resolves a missing table as an empty chest, logs nothing a player will see, and the ruin is
	 * simply disappointing. Every key the mod names must have a file behind it.
	 */
	@Test
	void everyTableTheModNamesIsATableTheModShips() {
		for (ResourceKey<LootTable> table : ModLootTables.all()) {
			Identifier id = table.identifier();
			Path file = Path.of("src/main/generated/data", id.getNamespace(), "loot_table",
					id.getPath() + ".json");

			assertTrue(Files.exists(file), table.identifier() + " is placed but has no table at "
					+ file + "; run ./gradlew runDatagen");
		}
	}

	private static List<LootPlacement> placeAll(long regionSeed) {
		List<LootPlacement> placements = new ArrayList<>();

		for (BlockPos pos : CONTAINERS) {
			placements.add(ContainerLoot.derive(regionSeed, pos, ModLootTables.DWARVEN_RUIN_CHEST));
		}

		return placements;
	}

	/** Installs unrelated regions until {@code pos} is pushed out of the bounded resident set. */
	private static void evict(RegionCache cache, RegionPos pos) {
		for (int i = 0; i < cache.capacity() + 1; i++) {
			cache.install(generate(new RegionPos(100 + i, 100)));
		}

		assertFalse(cache.isResident(pos), pos + " survived eviction pressure");
	}

	private static long seedOf(RegionPos pos) {
		return RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z());
	}

	private static GeneratedRegion generate(RegionPos pos) {
		return RegionGenerator.generate(pos, seedOf(pos), SKELETON,
				CatchUpSpan.none(RegionState.FIRST_YEAR));
	}

	private static Tag encode(FigureLedgerData figures) {
		return FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, figures).getOrThrow();
	}

	private static Tag encode(ContentLedgerData works) {
		return ContentLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, works).getOrThrow();
	}
}
