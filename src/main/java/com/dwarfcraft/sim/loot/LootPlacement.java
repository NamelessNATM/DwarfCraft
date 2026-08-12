package com.dwarfcraft.sim.loot;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.Objects;

/**
 * What a container is given at realisation: a table to roll and the seed to roll it with (§S4.4).
 *
 * <p>Not what is in it. The mod never decides that a chest holds three iron ingots — it decides
 * which table the chest points at, and vanilla resolves that table into items the first time
 * somebody opens the chest. Everything downstream of that point is vanilla's, including the items,
 * the chunk data they live in and the moment the chunk becomes dirty (§S6.2).
 *
 * <p>The seed is here because the contents have to be reproducible <em>and</em> unopened. Vanilla
 * already stores a loot seed per container for exactly this reason; deriving ours rather than
 * rolling one means a container's future contents are a function of where it is, so re-deriving a
 * region hands the same chest the same table and the same seed as the pass that first placed it.
 */
public record LootPlacement(ResourceKey<LootTable> table, long seed) {
	public LootPlacement {
		Objects.requireNonNull(table, "table");
	}

	@Override
	public String toString() {
		return "LootPlacement[" + table.identifier() + " @ " + Long.toHexString(seed) + "]";
	}
}
