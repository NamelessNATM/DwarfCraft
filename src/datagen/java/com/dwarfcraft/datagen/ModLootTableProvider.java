package com.dwarfcraft.datagen;

import com.dwarfcraft.registry.ModLootTables;
import com.dwarfcraft.sim.loot.SiteBookFunction;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/**
 * The mod's loot tables, as JSON.
 *
 * <p>What a placed container holds is content, and content is data (§S11.1): this emits ordinary
 * datapack files that the vanilla loader reads, so a datapack can override any of them and nothing
 * downstream can tell the difference between a table the mod shipped and one a player wrote.
 *
 * <p>The book entry is §S9.4's payoff: {@link SiteBookFunction} reads the global ledgers at roll
 * time and turns that entry into a copy of something the site actually wrote or copied (§2.4). The
 * table itself still names no work and no author — what a ruin holds is its own history, not a list
 * anybody shipped — and a datapack that drops the function gets a blank book back rather than a
 * broken table.
 */
public final class ModLootTableProvider extends LootTableProvider {
	public ModLootTableProvider(FabricPackOutput output,
			CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Set.of(), List.of(new SubProviderEntry(
				lookup -> (LootTableSubProvider) ModLootTableProvider::generate,
				LootContextParamSets.CHEST)), registries);
	}

	private static void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> tables) {
		tables.accept(ModLootTables.DWARVEN_RUIN_CHEST, LootTable.lootTable()
				.withPool(LootPool.lootPool()
						.setRolls(UniformGenerator.between(2, 5))
						.add(LootItem.lootTableItem(Items.IRON_INGOT)
								.apply(SetItemCountFunction.setCount(UniformGenerator.between(1, 4))))
						.add(LootItem.lootTableItem(Items.COAL)
								.apply(SetItemCountFunction.setCount(UniformGenerator.between(2, 6))))
						.add(LootItem.lootTableItem(Items.GOLD_NUGGET)
								.apply(SetItemCountFunction.setCount(UniformGenerator.between(1, 8))))
						.add(LootItem.lootTableItem(Items.BONE)
								.apply(SetItemCountFunction.setCount(UniformGenerator.between(1, 3))))
						.add(LootItem.lootTableItem(Items.WRITTEN_BOOK)
								.apply(SiteBookFunction.siteBook()))));
	}
}
