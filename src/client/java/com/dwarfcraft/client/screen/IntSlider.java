package com.dwarfcraft.client.screen;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

/**
 * A slider over a range of whole numbers, snapping to a step.
 *
 * <p>Vanilla's sliders are built out of {@code OptionInstance}, which is the options-screen
 * machinery and carries a saved value with it. These dials are pending state on a screen that has
 * not created a world yet, so they report changes to a consumer and store nothing.
 *
 * <p>The step exists because both dials it serves are read by people, not tuned by them: a
 * pre-history of 275 years is not a more considered choice than 300, and a slider that can land on
 * it only makes the number harder to say out loud.
 */
final class IntSlider extends AbstractSliderButton {
	private final int min;

	private final int max;

	private final int step;

	private final String translationKey;

	private final IntConsumer onChange;

	IntSlider(int width, int min, int max, int step, int initial, String translationKey,
			IntConsumer onChange) {
		super(0, 0, width, DEFAULT_HEIGHT, Component.empty(), fraction(initial, min, max));
		this.min = min;
		this.max = max;
		this.step = step;
		this.translationKey = translationKey;
		this.onChange = onChange;
		updateMessage();
	}

	private static double fraction(int value, int min, int max) {
		return max == min ? 0.0 : (double) (Math.clamp(value, min, max) - min) / (max - min);
	}

	/** The whole number the handle is currently over. */
	private int intValue() {
		int raw = min + (int) Math.round(value * (max - min));
		int snapped = Math.round((float) (raw - min) / step) * step + min;
		return Math.clamp(snapped, min, max);
	}

	@Override
	protected void updateMessage() {
		setMessage(Component.translatable(translationKey, intValue()));
	}

	@Override
	protected void applyValue() {
		onChange.accept(intValue());
	}
}
