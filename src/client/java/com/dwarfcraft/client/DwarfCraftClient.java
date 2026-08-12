package com.dwarfcraft.client;

import com.dwarfcraft.client.screen.SizingButton;

import net.fabricmc.api.ClientModInitializer;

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
	}

	/**
	 * The folder worlds are saved into, which is the volume the sizing menu's disk estimate has to
	 * be measured against — not the game directory, which can sit on a different one.
	 */
	public static Path savesDirectory(Minecraft client) {
		return client.getLevelSource().getBaseDir();
	}
}
