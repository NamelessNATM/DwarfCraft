package com.dwarfcraft.datagen;

import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;

public class DwarfCraftDataGenerator implements DataGeneratorEntrypoint {
	@Override
	public void onInitializeDataGenerator(FabricDataGenerator generator) {
		// Providers are added to a pack here; output lands in src/main/generated.
		FabricDataGenerator.Pack pack = generator.createPack();

		pack.addProvider(ModLootTableProvider::new);
	}
}
