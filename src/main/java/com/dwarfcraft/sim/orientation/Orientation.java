package com.dwarfcraft.sim.orientation;

import java.util.Objects;

/**
 * One figure's interest on both axes: the derived answer, never a stored one (§C1).
 *
 * <p>Obtained from {@link Orientations#derive} and nothing else. There is no codec here and there
 * is deliberately no way to build one out of a save — a figure realised, evicted and realised again
 * gets the same answer because the answer is a function of who they are, exactly as personality and
 * the natural-death year are.
 *
 * <p><b>Same-sex and other-sex are independent draws.</b> A figure may marry on both axes, on
 * neither, or on either one alone, and no code anywhere writes the opposite-sex case as a rule with
 * the rest as exceptions — the marriage gate asks one question, {@link #marries(Attraction)}, and
 * the pairing it allows falls out of the two figures' flags.
 */
public record Orientation(Interest towardSameSex, Interest towardOtherSex) {
	public Orientation {
		Objects.requireNonNull(towardSameSex, "towardSameSex");
		Objects.requireNonNull(towardOtherSex, "towardOtherSex");
	}

	/** How far this figure's interest goes on {@code axis}. */
	public Interest on(Attraction axis) {
		return switch (Objects.requireNonNull(axis, "axis")) {
			case SAME_SEX -> towardSameSex;
			case OTHER_SEX -> towardOtherSex;
		};
	}

	/**
	 * Whether this figure could marry someone on {@code axis}. The marriage gate runs this once per
	 * figure and rejects unless both answers hold, which is the cross-check in both directions the
	 * births design describes: interest is not assumed mutual.
	 */
	public boolean marries(Attraction axis) {
		return on(axis).marries();
	}

	@Override
	public String toString() {
		return "same " + towardSameSex + ", other " + towardOtherSex;
	}
}
