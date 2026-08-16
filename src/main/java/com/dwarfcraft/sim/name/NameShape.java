package com.dwarfcraft.sim.name;

import net.minecraft.util.RandomSource;

import java.util.Objects;

/**
 * Which of the two forms a name carries (§S10.7). The compound pair, the full descriptive form, or
 * both — and never neither, which is the constraint that closes {@link NameType}'s algebra.
 *
 * <p><b>One weighted draw over three outcomes, not DF's nested three (§S10.14).</b> DF selects the
 * shape through nested branches with a magic-divide at the bottom; the distribution is identical and
 * the nesting is how the branches were written. What does not survive the collapse is nothing —
 * except the "both" arm's extra coin, which is a real effect on output and is drawn in
 * {@link FullForm} rather than here, so that it survives regardless of how the shape is selected.
 *
 * <p>§S10.7's three classes are the same table read at three points: class A always lands
 * {@link #COMPOUND_ONLY}, class C always {@link #FULL_FORM_ONLY}, and class B is a third each way.
 * There is no per-class branch here because there is no per-class mechanism.
 */
public enum NameShape {
	/** <i>Ironfist.</i> A settlement's own name, and a person's (§S10.7). */
	COMPOUND_ONLY(true, false),

	/** <i>Ironfist the Lost Door.</i> */
	BOTH(true, true),

	/** <i>The Lost Door.</i> What a polity, a region or a beast gets. */
	FULL_FORM_ONLY(false, true);

	private final boolean compound;
	private final boolean fullForm;

	NameShape(boolean compound, boolean fullForm) {
		this.compound = compound;
		this.fullForm = fullForm;
	}

	/**
	 * One draw against {@code row}'s three derived outcomes.
	 *
	 * <p>Takes exactly one value from {@code random} for every row, including the degenerate corners:
	 * a class-A row consumes the same draw a class-B row does, so changing a row's rates cannot shift
	 * what a later slot in the same name draws. That is what makes the rates data rather than a
	 * branch.
	 */
	public static NameShape select(NameType row, RandomSource random) {
		Objects.requireNonNull(row, "row");
		Objects.requireNonNull(random, "random");

		double roll = random.nextDouble();
		double compoundOnly = row.compoundOnly();

		if (roll < compoundOnly) {
			return COMPOUND_ONLY;
		}

		return roll < compoundOnly + row.both() ? BOTH : FULL_FORM_ONLY;
	}

	/** Whether this shape carries the compound pair — slots 0 and 1. */
	public boolean compound() {
		return compound;
	}

	/** Whether it carries the descriptive form — the adjectives, the prefix, the noun, the of-phrase. */
	public boolean fullForm() {
		return fullForm;
	}
}
