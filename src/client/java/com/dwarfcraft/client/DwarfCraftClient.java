package com.dwarfcraft.client;

import com.dwarfcraft.client.render.DwarfRenderer;
import com.dwarfcraft.client.render.ElfRenderer;
import com.dwarfcraft.client.render.GoblinRenderer;
import com.dwarfcraft.client.render.ModModelLayers;
import com.dwarfcraft.client.screen.SizingButton;
import com.dwarfcraft.registry.ModEntities;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

import net.minecraft.client.Minecraft;

import java.nio.file.Path;

public class DwarfCraftClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Rendering, screens, and keybinds only. The client never decides simulation state.

		// The world sizing menu (§S7.1b). It writes game rules on the world-creation screen and
		// nothing else: what those rules mean is settled by the server at founding, and this side
		// only renders what the shared sizing model derives from them.
		SizingButton.register();

		// The dwarf body. Geometry and renderer only — nothing here decides that a dwarf exists.
		ModModelLayers.init();
		EntityRendererRegistry.register(ModEntities.DWARF, DwarfRenderer::new);
		EntityRendererRegistry.register(ModEntities.ELF, ElfRenderer::new);
		EntityRendererRegistry.register(ModEntities.GOBLIN, GoblinRenderer::new);
	}

	/**
	 * The folder worlds are saved into, which is the volume the sizing menu's disk estimate has to
	 * be measured against — not the game directory, which can sit on a different one.
	 */
	public static Path savesDirectory(Minecraft client) {
		return client.getLevelSource().getBaseDir();
	}
}
