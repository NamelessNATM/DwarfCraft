package com.dwarfcraft.sim.orientation;

/**
 * The two axes an orientation is stated on: interest in one's own sex, and interest in the other.
 *
 * <p><b>Relative to the figure, not absolute (§C1).</b> DF states orientation as interest in males
 * and interest in females, per caste — four numbers, because the answer depends on which caste is
 * asking. Stated as same-sex and other-sex it is two numbers and the figure's own sex is not an
 * input, which is what lets orientation derive from identity alone while sex is still a system
 * nothing in this tree has. The marriage gate resolves the axis when it compares a pair: given two
 * figures it knows whether they share a sex, and reads each one's flags on the axis that answer
 * selects.
 *
 * <p>It is also the difference between a race declaring a distribution and a race declaring the
 * same distribution twice. "Five percent of us are uninterested in the other sex" is one statement
 * about a people; "five percent of us are uninterested in women" is a statement about half of them
 * and a different statement about the other half, and a pack author writing the second has to state
 * both halves consistently or produce a people where nobody is interested in anybody.
 *
 * <p>{@link #key()} is frozen: it is an input to the derivation, so renaming one re-draws that axis
 * for every figure in every world, and renaming the Java constant alone does not.
 */
public enum Attraction {
	/** Interest in figures of the same sex as this one. */
	SAME_SEX("same_sex"),

	/** Interest in figures of the other sex. */
	OTHER_SEX("other_sex");

	private final String key;

	Attraction(String key) {
		this.key = key;
	}

	/** Frozen derivation input and datapack field name. Changing one re-draws that axis. */
	public String key() {
		return key;
	}

	/** For figure sheets and command output once anything renders these (legibility). */
	public String translationKey() {
		return "dwarfcraft.attraction." + key;
	}
}
