package com.dwarfcraft.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * What is on screen between the abort being accepted and the world being gone (§S3.2.4, T2.6f).
 *
 * <p><b>Measured.</b> The founding stops within about two seconds of the abort — it is checked at
 * every year boundary — and what follows is the shutdown save, 56 seconds of it after twelve seconds
 * of a medium founding, under a single vanilla {@code Saving chunks} line and then nothing. The
 * screen went dead for the whole of that, so a player who had just clicked a button watched an
 * unresponsive window and had every reason to kill the game — which is the one action that leaves
 * the husk this world is being deleted to avoid.
 *
 * <p><b>So the three things a person needs are on it.</b> That the click landed, that what is taking
 * the time is a save and not the founding they just abandoned carrying on regardless, and that time
 * is passing — the clock is the part that does the work, because a static message and a hung game
 * look identical. Vanilla shows its own {@code Saving world} screen for exactly this stretch, on
 * exactly this reasoning; this screen is that one plus the two sentences the situation needs.
 *
 * <p>The lines are a static method for {@code AbandoningWorldTest}'s sake, which reads them against
 * the shipped language file: a missing key here renders as {@code dwarfcraft.founding.abandoning} in
 * the middle of the one screen a player is stuck on with no console.
 */
public final class AbandoningWorld extends Screen {
	/** One line of the readout, matching the font's line height. */
	private static final int LINE = 12;

	/** Where the block of text sits, as a fraction of the screen's height. */
	private static final int TOP = 3;

	private final long began = System.nanoTime();

	public AbandoningWorld() {
		super(Component.translatable("dwarfcraft.founding.abandoning"));
	}

	/**
	 * What the abandoning says, after {@code elapsedMillis} of it.
	 *
	 * <p>The order is the order the questions arrive in: did the click land, what is taking the time,
	 * and what happens when it is over.
	 */
	public static List<Component> lines(long elapsedMillis) {
		return List.of(
				Component.translatable("dwarfcraft.founding.abandoning"),
				Component.translatable("dwarfcraft.founding.abandoning.saving",
						FoundingReadout.duration(elapsedMillis)).withStyle(ChatFormatting.GRAY),
				Component.translatable("dwarfcraft.founding.abandoning.next")
						.withStyle(ChatFormatting.GRAY));
	}

	/**
	 * Esc does nothing, because there is nothing behind this screen to go back to: the client has
	 * already given up its handle on the server and the level is on its way to being deleted.
	 */
	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY,
			float partialTick) {
		super.extractRenderState(extractor, mouseX, mouseY, partialTick);

		// Read at render time rather than kept on a field a tick updates, because nothing is ticking:
		// the client thread is inside the wait in AbandonedCreation, drawing frames itself.
		List<Component> lines = lines(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began));
		int y = height / TOP;

		for (Component line : lines) {
			extractor.centeredText(font, line, width / 2, y, 0xFFFFFFFF);
			y += LINE;
		}
	}
}
