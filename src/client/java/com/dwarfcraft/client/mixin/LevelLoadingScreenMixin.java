package com.dwarfcraft.client.mixin;

import com.dwarfcraft.client.screen.FoundingReadout;
import com.dwarfcraft.sim.history.FoundingInProgress;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Puts the founding's attempts, and a way out of them, on the screen the player is already looking
 * at (§S3.2.4). If this silently stops applying, a re-rolling founding is a frozen loading screen
 * again and the only record of it is the log, so both injections are {@code require = 1}.
 *
 * <p><b>Why a mixin</b> (mixins.md's three questions). There is no Fabric API for adding anything to
 * the level-loading screen. An {@code @Accessor} cannot help: what is needed is a widget in this
 * screen's own children and text in its own render pass, not a field to read. And it cannot live in
 * our own class, because the alternative — swapping in a screen of ours for the duration — replaces
 * the progress bar the player is watching with one we would have to rebuild from state we do not
 * have. This screen is the right screen; it is missing three lines and a button.
 *
 * <p><b>What vanilla does here.</b> {@code LevelLoadingScreen.extractRenderState} calls
 * {@code super.extractRenderState} first — which draws {@code Screen}'s renderables, so a widget
 * added here is drawn and clicked by the ordinary machinery — and then draws the chunk map, the
 * "downloading terrain" caption and the progress bar. Injecting at {@code RETURN} puts our lines
 * over all of it. {@code tick()} is vanilla's own per-frame call during a world load:
 * {@code Minecraft.doWorldLoad} calls it directly, once per turn of the wait loop.
 *
 * <p><b>The button is nothing on its own.</b> It sets a flag; the founding notices at its next year
 * boundary and stops itself. It is also unclickable without {@link MinecraftWorldLoadMixin}, which
 * is what makes this screen able to receive input at all while a world is being created.
 */
@Mixin(LevelLoadingScreen.class)
abstract class LevelLoadingScreenMixin extends Screen {
	/** Wide enough for the sentence, which is longer than a one-word button because it says where it goes. */
	@Unique
	private static final int DWARFCRAFT$ABORT_WIDTH = 200;

	/** How far the button's top sits above the bottom edge. */
	@Unique
	private static final int DWARFCRAFT$ABORT_BOTTOM = 46;

	/** One line of the readout, matching the font's line height. */
	@Unique
	private static final int DWARFCRAFT$LINE = 12;

	/** Present only while a founding is running. Null the rest of the time, including on every ordinary world load. */
	@Unique
	private Button dwarfcraft$abort;

	private LevelLoadingScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "tick", at = @At("HEAD"), require = 1)
	private void dwarfcraft$offerTheWayOut(CallbackInfo callback) {
		if (!FoundingInProgress.founding()) {
			// Either this was an ordinary world load, or the founding finished. Either way the
			// button is removed rather than left disabled: a dead control on a screen that is about
			// to hand over to the world is worse than no control.
			if (dwarfcraft$abort != null) {
				removeWidget(dwarfcraft$abort);
				dwarfcraft$abort = null;
			}

			return;
		}

		if (dwarfcraft$abort != null) {
			// Every tick, not once: this screen has no layout to reposition it, and the window can
			// now be resized during a world creation precisely because MinecraftWorldLoadMixin
			// started delivering events. A button left at the old height is one off the bottom edge.
			dwarfcraft$place(dwarfcraft$abort);
			return;
		}

		dwarfcraft$abort = Button.builder(Component.translatable("dwarfcraft.founding.abort"),
				button -> {
					// The flag, and nothing else. Stopping a founding from the client thread would
					// be reaching into a simulation mid-year from the wrong thread; the founding
					// stops itself, between two whole years, where its own state is consistent.
					FoundingInProgress.requestAbort();

					button.setMessage(Component.translatable("dwarfcraft.founding.abandoning"));
					button.active = false;
				})
				.bounds(0, 0, DWARFCRAFT$ABORT_WIDTH, Button.DEFAULT_HEIGHT)
				.build();

		dwarfcraft$place(dwarfcraft$abort);
		addRenderableWidget(dwarfcraft$abort);
	}

	/** Centred, a button's height off the bottom, with the readout's lines above it. */
	@Unique
	private void dwarfcraft$place(Button button) {
		button.setX((width - DWARFCRAFT$ABORT_WIDTH) / 2);
		button.setY(height - DWARFCRAFT$ABORT_BOTTOM);
	}

	@Inject(method = "extractRenderState", at = @At("RETURN"), require = 1)
	private void dwarfcraft$sayWhatItIsDoing(GuiGraphicsExtractor extractor, int mouseX, int mouseY,
			float partialTick, CallbackInfo callback) {
		List<Component> lines = FoundingReadout.lines(FoundingInProgress.current());
		int y = height - DWARFCRAFT$ABORT_BOTTOM - 6 - lines.size() * DWARFCRAFT$LINE;

		for (Component line : lines) {
			extractor.centeredText(font, line, width / 2, y, 0xFFFFFFFF);
			y += DWARFCRAFT$LINE;
		}
	}
}
