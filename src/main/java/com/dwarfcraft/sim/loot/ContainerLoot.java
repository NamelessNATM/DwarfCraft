package com.dwarfcraft.sim.loot;

import com.dwarfcraft.sim.random.RandomScope;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.Objects;

/**
 * Decides what table a container at a given place points at. Pure, and derived rather than stored
 * (§S5.1).
 *
 * <p>Look at what this class can reach: a seed, a position and a table key. No level, no ledger, no
 * region storage, no server. It cannot write anything, so placing loot cannot dirty a region — the
 * property is structural rather than a promise, and there is no path through here that could
 * accidentally acquire one.
 *
 * <p><b>Why derive rather than store.</b> A chest that recorded its own loot seed would be a chest
 * whose seed has to survive eviction, which means region state, which means an unopened chest
 * dirties a region just by existing. Deriving it from {@code (regionSeed, position)} costs nothing
 * on disk and is defined for containers that have never been placed — which is what lets a region
 * be dropped, re-derived and hand the same chest the same table and the same seed.
 *
 * <p>The seed is drawn inside a scope named for the container, so a chest's stream is its own: a
 * feature that starts drawing an extra random number during generation cannot shift the loot of
 * every chest in the region (§S5.3).
 */
public final class ContainerLoot {
	/** The scope all container loot hangs under, so nothing else can collide with these streams. */
	private static final String SCOPE = "loot";

	private ContainerLoot() {
	}

	/**
	 * The table and seed for the container at {@code pos} in a region generated from
	 * {@code regionSeed}.
	 *
	 * <p>Deterministic and total: the same three arguments always produce the same placement, on
	 * any thread, in any session, whether or not that container has ever been built.
	 */
	public static LootPlacement derive(long regionSeed, BlockPos pos, ResourceKey<LootTable> table) {
		Objects.requireNonNull(pos, "pos");
		Objects.requireNonNull(table, "table");

		try (RandomScope loot = RandomScope.root(regionSeed, SCOPE);
				RandomScope container = loot.push(tag(pos))) {
			return new LootPlacement(table, container.random().nextLong());
		}
	}

	/**
	 * The container's provenance tag. Absolute block coordinates rather than region-relative ones:
	 * the position is what makes the stream this chest's own, and a relative tag would give the same
	 * stream to the chest at the same offset in every region — which is only invisible until two
	 * regions share a seed pin.
	 */
	private static String tag(BlockPos pos) {
		return "container:" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
	}
}
