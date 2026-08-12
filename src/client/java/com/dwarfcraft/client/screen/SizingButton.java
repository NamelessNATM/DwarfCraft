package com.dwarfcraft.client.screen;

import com.dwarfcraft.client.DwarfCraftClient;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;

/**
 * Hangs the sizing menu off the world-creation screen.
 *
 * <p><b>A button on vanilla's screen rather than a tab inside it.</b> The create-world screen's tabs
 * are a private layout built in its {@code init}, and reaching into it would be a mixin against a
 * screen Mojang re-lays-out most versions. A button added after init is the supported surface, and
 * the thing it opens is our own screen, which is where the complexity actually lives.
 *
 * <p>The button is positioned relative to the screen's own bottom edge rather than at a fixed
 * offset, so it moves with the window instead of landing on top of Create when someone resizes.
 */
public final class SizingButton {
	private static final Component LABEL = Component.translatable("dwarfcraft.sizing.open");

	private static final int WIDTH = 120;

	private static final int MARGIN = 6;

	private SizingButton() {
	}

	/** Registered once, at client init. */
	public static void register() {
		ScreenEvents.AFTER_INIT.register(SizingButton::onScreenInit);
	}

	private static void onScreenInit(Minecraft client, Screen screen, int width, int height) {
		if (!(screen instanceof CreateWorldScreen createWorld)) {
			return;
		}

		Button button = Button.builder(LABEL, pressed -> open(client, createWorld))
				.bounds(MARGIN, height - Button.DEFAULT_HEIGHT - MARGIN, WIDTH, Button.DEFAULT_HEIGHT)
				.build();

		// Fabric's list is the screen's live widget list, so adding to it is the same as the screen
		// having built the button itself — including being cleared and re-added on every resize,
		// which is why this runs on every init rather than once.
		Screens.getWidgets(screen).add(button);
	}

	/**
	 * Opens the menu onto the world-creation screen's own pending game rules, so Done writes into
	 * the rules this world is about to be created with rather than into a copy nothing reads.
	 */
	private static void open(Minecraft client, CreateWorldScreen createWorld) {
		client.setScreenAndShow(new SizingScreen(createWorld, createWorld.getUiState().getGameRules(),
				DwarfCraftClient.savesDirectory(client)));
	}
}
