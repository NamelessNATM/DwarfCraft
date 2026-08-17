package com.dwarfcraft.client.screen;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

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

	private final IntFunction<Component> label;

	private final IntConsumer onChange;

	IntSlider(int width, int min, int max, int step, int initial, String translationKey,
			IntConsumer onChange) {
		this(width, min, max, step, initial,
				value -> Component.translatable(translationKey, value), onChange);
	}

	/**
	 * The same slider with the label worked out per value rather than substituted into one key.
	 *
	 * <p>The civilization dial needs it: its lowest position is not a count but the absence of one,
	 * and a slider that rendered "Civilizations: -1" would be showing a number no world can have
	 * (§S3.2.1).
	 */
	IntSlider(int width, int min, int max, int step, int initial, IntFunction<Component> label,
			IntConsumer onChange) {
		super(0, 0, width, DEFAULT_HEIGHT, Component.empty(), fraction(initial, min, max));
		this.min = min;
		this.max = max;
		this.step = step;
		this.label = label;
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
		setMessage(label.apply(intValue()));
	}

	@Override
	protected void applyValue() {
		onChange.accept(intValue());
	}
}
