package com.dwarfcraft.sim.loot;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.Objects;

/**
 * Hands a container the table it is to roll, and stops there (§S4.4).
 *
 * <p>The whole of the mod's involvement with chest contents is this one call. It sets vanilla's own
 * loot-table and loot-seed fields — the same ones a vanilla dungeon chest uses — and generates no
 * items. Vanilla rolls the table when a player first opens the container, writes the result into
 * chunk data, and owns it from then on (§S6.2).
 *
 * <p><b>Placed once, at realisation.</b> This runs while a container is being built, never on
 * region re-entry: blocks are chunk data, and a chunk that already exists is not re-generated.
 * Re-deriving a region therefore cannot refill a chest, which is the failure §S6.3 warns about in
 * its sharpest form — a player empties a chest, walks away far enough for the region to be evicted,
 * comes back and finds the loot restored.
 *
 * <p>Both guards below exist to make that impossible to reach by accident rather than by review: a
 * container with contents, or with a different table already on it, is one the world has moved on
 * from, and this refuses it loudly instead of overwriting it.
 */
public final class LootPlacer {
	private LootPlacer() {
	}

	/**
	 * Points the container at {@code pos} at its table. Idempotent for an untouched container that
	 * already carries exactly this placement, so a generation pass that runs the same placement
	 * twice is not an error.
	 *
	 * @throws IllegalArgumentException if there is no container there — placing loot into thin air
	 *     is a bug in the caller's placement data, and silently doing nothing would hide it
	 * @throws IllegalStateException if the container has contents or a different table
	 */
	public static void place(BlockGetter level, BlockPos pos, LootPlacement placement) {
		Objects.requireNonNull(level, "level");
		Objects.requireNonNull(pos, "pos");
		Objects.requireNonNull(placement, "placement");

		BlockEntity blockEntity = level.getBlockEntity(pos);

		if (!(blockEntity instanceof RandomizableContainer container)) {
			throw new IllegalArgumentException("nothing at " + pos + " can hold loot"
					+ (blockEntity == null ? "; there is no block entity there" : ", it is a "
							+ blockEntity.getClass().getSimpleName()));
		}

		if (!container.isEmpty()) {
			throw new IllegalStateException("the container at " + pos + " already holds items; "
					+ "loot tables are placed as a container is built, never onto one the world has "
					+ "already used");
		}

		ResourceKey<LootTable> existing = container.getLootTable();

		if (existing != null) {
			if (existing.equals(placement.table()) && container.getLootTableSeed() == placement.seed()) {
				return;
			}

			throw new IllegalStateException("the container at " + pos + " already points at "
					+ existing.identifier() + "; replacing it with " + placement.table().identifier()
					+ " would re-roll contents the world has already committed to");
		}

		container.setLootTable(placement.table(), placement.seed());
		blockEntity.setChanged();
	}
}
