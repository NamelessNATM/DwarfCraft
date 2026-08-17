package com.dwarfcraft.client.screen;

import com.dwarfcraft.client.DwarfCraftClient;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Hangs the sizing menu off the world-creation screen, beside Game Rules.
 *
 * <p><b>In the More tab's own grid, which is where vanilla puts a settings page visited before
 * creation.</b> Game Rules, Experiments and Data Packs are all buttons in that grid, each opening a
 * screen of its own; this is the same kind of thing and it goes in the same place. It is not a
 * fourth tab: 26.2's tab row is Game / World / More, Game Rules is not a tab, and a tab is also the
 * one thing here that cannot be done without a mixin — {@code MenuTabBar} is built in the
 * create-world screen's constructor, while the tab list and each tab's layout are public.
 *
 * <p><b>It participates in that grid rather than sitting at a coordinate.</b> The first version was
 * placed at a fixed {@code x} against the screen's bottom edge, which put it on top of Create New
 * World at every effective width under about 560 scaled pixels — vanilla centres a 308-wide footer
 * there, so at GUI scale 2 on an 854-pixel window the two overlapped by 67 pixels and clipped the
 * C. Anything absolutely positioned on somebody else's laid-out screen has that bug waiting in it;
 * a cell in their grid does not.
 *
 * <p>Added on every screen init, because the widgets are rebuilt then — and added only once per
 * layout, because the tabs outlive a re-init and a button appended twice is a button that piles up
 * every time the window is resized.
 */
public final class SizingButton {
	private static final Component LABEL = Component.translatable("dwarfcraft.sizing.open");

	/** Vanilla's own key for the tab Game Rules lives on, so the match survives a translation. */
	private static final Component MORE_TAB = Component.translatable("createWorld.tab.more.title");

	/** What vanilla's buttons in that grid are, so ours is not the odd width in the column. */
	private static final int WIDTH = 210;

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

		for (GuiEventListener child : Screens.getWidgets(screen)) {
			if (child instanceof TabNavigationBar bar) {
				for (Tab tab : bar.getTabs()) {
					if (tab instanceof GridLayoutTab grid && MORE_TAB.equals(tab.getTabTitle())) {
						addTo(grid, client, createWorld);
					}
				}
			}
		}
	}

	private static void addTo(GridLayoutTab tab, Minecraft client, CreateWorldScreen createWorld) {
		appendOnce((GridLayout) tab.getLayout(), pressed -> open(client, createWorld));
	}

	/**
	 * Appends the button to the grid, in the column vanilla's own buttons are in and the row after
	 * the last of them — and does nothing if it is already there.
	 *
	 * <p>Taken as a bare {@code GridLayout} rather than reached through the tab so that
	 * {@code ScreenGeometryTest} can call it five times and count the rows. The first version added
	 * on every screen init and never checked, and a scale sweep left six buttons stacked at three
	 * stale positions, all still clickable.
	 */
	static void appendOnce(GridLayout layout, Button.OnPress onPress) {
		int rows = 0;

		for (LayoutElement element : children(layout)) {
			if (element instanceof AbstractWidget widget && LABEL.equals(widget.getMessage())) {
				return;
			}

			rows++;
		}

		layout.addChild(Button.builder(LABEL, onPress).width(WIDTH).build(), rows, 0);
	}

	private static List<LayoutElement> children(GridLayout layout) {
		List<LayoutElement> children = new ArrayList<>();
		layout.visitChildren(children::add);
		return children;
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
