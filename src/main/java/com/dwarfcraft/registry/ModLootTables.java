package com.dwarfcraft.registry;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.List;

/**
 * The mod's loot tables, named in one place.
 *
 * <p>These are keys, not content: what is in each table is datapack JSON produced by datagen, and
 * anything — the mod, a datapack, a player — can override a table by writing over that file. The
 * only thing Java knows is which key a placed container points at (§S4.4).
 *
 * <p>A second naming site is how a placement ends up pointing at a table id that no longer exists,
 * which vanilla resolves as an empty chest and no error at all.
 */
public final class ModLootTables {
	/** What a dwarven ruin's container holds. Placed by realisation, rolled by vanilla on open. */
	public static final ResourceKey<LootTable> DWARVEN_RUIN_CHEST = key("chests/dwarven_ruin");

	private ModLootTables() {
	}

	/** Every table the mod ships, for datagen and for the tests that check they all exist. */
	public static List<ResourceKey<LootTable>> all() {
		return List.of(DWARVEN_RUIN_CHEST);
	}

	private static ResourceKey<LootTable> key(String path) {
		return ResourceKey.create(Registries.LOOT_TABLE, DwarfCraft.id(path));
	}
}
