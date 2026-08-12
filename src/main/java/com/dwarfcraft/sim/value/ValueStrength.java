package com.dwarfcraft.sim.value;

/**
 * The scale a value strength runs on, and the answer §E6 gives when no tier holds one.
 *
 * <p><b>One constant, two bounds.</b> §E9.3 leaves the range as a tuning constant, so the range is
 * written once as {@link #EXTENT} and both ends are derived from it. A pair of independently
 * declared bounds is the shape that lets a retune move one end and leave the other, and an
 * asymmetric scale would quietly bias every profile generated over it — a religion rolling uniformly
 * across −50..40 cares about more things than it disdains, for no reason anybody chose.
 *
 * <p>{@link #NEUTRAL} is not a bound but the bottom of §E6's walk: a figure with no position at any
 * tier does not care either way, which is a real answer rather than a missing one. This is why the
 * values chain needs no complete tier the way §E3's ethics chain needs its baseline — ethics falls
 * through to NOT_APPLICABLE, which cannot be told apart from a hole in the data, and zero can.
 */
public final class ValueStrength {
	/** The tuning constant of §E9.3. Entry 7 gives 50; both bounds are read off it. */
	public static final int EXTENT = 50;

	/** Strongest possible disdain. */
	public static final int MIN = -EXTENT;

	/** Strongest possible regard. */
	public static final int MAX = EXTENT;

	/** Caring neither way — what §E6's chain resolves to when no tier has a position. */
	public static final int NEUTRAL = 0;

	private ValueStrength() {
	}

	/** Whether {@code strength} sits on the scale. */
	public static boolean isValid(int strength) {
		return strength >= MIN && strength <= MAX;
	}

	/**
	 * {@code strength}, or an exception naming {@code what}. Callers validate where the value enters
	 * the sim; resolution itself never fails (§E6).
	 */
	public static int require(int strength, Object what) {
		if (!isValid(strength)) {
			throw new IllegalArgumentException(what + " holds a strength of " + strength
					+ ", outside the scale " + MIN + ".." + MAX + " (§E4)");
		}

		return strength;
	}
}
