package com.dwarfcraft.sim.marriage;

import java.util.Locale;

/**
 * Why {@link MarriageGate} refused a pair (§C2).
 *
 * <p><b>A reason rather than a boolean, because the gate is a thing a player can be affected by.</b>
 * A match that never happens is invisible unless something can say what stopped it, and the five
 * conditions fail for five very different reasons — one of them is "they are siblings" and another
 * is "she is nine". A debug command that could only report <em>no</em> would make the marriage
 * system exactly the unexplainable black box the legibility rule exists to prevent.
 *
 * <p>Nothing branches on which one. The gate's callers ask whether the pair passed; this exists to
 * be printed and to be asserted on, so that each condition is separately testable rather than
 * inferred from a false.
 */
public enum Ineligibility {
	/**
	 * At least one of them does not marry on the axis the pair sits on. Cross-checked both ways:
	 * interest is not assumed mutual, and only {@link com.dwarfcraft.sim.orientation.Interest#MARRY}
	 * opens a marriage.
	 */
	ORIENTATION("orientation"),

	/** Different peoples. */
	RACE("race"),

	/** At least one of them is below their people's {@link com.dwarfcraft.sim.race.Race#adultAge}. */
	CHILD("child"),

	/**
	 * One is the other's parent or child, or they share a mother or a father. One generation deep
	 * plus full and half siblings — grandparents, aunts, nieces and cousins are deliberately not
	 * checked.
	 */
	KIN("kin"),

	/** Their birth years are further apart than the younger one's age allows. */
	AGE_GAP("age_gap");

	private final String key;

	Ineligibility(String key) {
		this.key = key;
	}

	/** For command output and debug screens (legibility). */
	public String translationKey() {
		return "dwarfcraft.ineligibility." + key;
	}

	@Override
	public String toString() {
		return key.toLowerCase(Locale.ROOT);
	}
}
