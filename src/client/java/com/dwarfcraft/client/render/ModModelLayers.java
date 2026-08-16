package com.dwarfcraft.client.render;

import com.dwarfcraft.DwarfCraft;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;

import net.minecraft.client.model.geom.ModelLayerLocation;

/**
 * Single entry point for model layer locations. A layer named in two places is a layer that gets
 * baked twice and diverges.
 */
public final class ModModelLayers {
	public static final ModelLayerLocation DWARF =
			new ModelLayerLocation(DwarfCraft.id("dwarf"), "main");

	public static final ModelLayerLocation ELF =
			new ModelLayerLocation(DwarfCraft.id("elf"), "main");

	public static final ModelLayerLocation GOBLIN =
			new ModelLayerLocation(DwarfCraft.id("goblin"), "main");

	private ModModelLayers() {
	}

	public static void init() {
		ModelLayerRegistry.registerModelLayer(DWARF, DwarfModel::createBodyLayer);
		ModelLayerRegistry.registerModelLayer(ELF, ElfModel::createBodyLayer);
		ModelLayerRegistry.registerModelLayer(GOBLIN, GoblinModel::createBodyLayer);
	}
}
