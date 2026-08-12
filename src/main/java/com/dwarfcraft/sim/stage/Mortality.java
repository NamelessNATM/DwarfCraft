package com.dwarfcraft.sim.stage;

import net.minecraft.util.RandomSource;

/**
 * The chance that a figure of a given age dies of age this year (§A7.1).
 *
 * <p><b>A hazard, not a lifespan.</b> The question asked every year is "does this person die now",
 * answered from the state they are in that year. It is not a span rolled at mint, and that is a
 * design decision rather than an implementation detail: most figures die of causes unknowable at
 * birth — war, murder, beasts — so a pre-rolled span would be a ceiling those causes override, and
 * two mechanisms would be doing one job with the ceiling silently winning ties.
 *
 * <p><b>Below {@code onsetAge} the chance is exactly zero</b>, and the pass takes no draw at all.
 * That is most of the population in most years, and it is what keeps the universal pass affordable
 * across {@code figures × years} of catch-up: for the great majority the year costs a subtraction
 * and a comparison.
 *
 * <p>The curve is a square rather than a line so that the last years are dangerous and the first
 * ones after onset are not, which is the shape a survival curve actually has. The two ages are
 * tuning (§A10) and want a running pass before they are argued about; nothing about the mechanism
 * depends on their values.
 *
 * @param onsetAge the age below which age alone kills nobody
 * @param fullAge the age at which it is certain
 */
public record Mortality(int onsetAge, int fullAge) {
	/** Human-ish, and provisional. Tuning (§A10.1), not a statement about how long dwarves live. */
	public static final Mortality DEFAULT = new Mortality(50, 110);

	public Mortality {
		if (onsetAge < 0) {
			throw new IllegalArgumentException("onset age cannot be negative, got " + onsetAge);
		}

		if (fullAge <= onsetAge) {
			throw new IllegalArgumentException("full age " + fullAge + " must be above onset age "
					+ onsetAge + "; a curve with no span between them is a lifespan, not a hazard");
		}
	}

	/** The chance someone aged {@code age} dies of age this year: 0 below onset, 1 at full age. */
	public float chance(int age) {
		if (age < onsetAge) {
			return 0f;
		}

		if (age >= fullAge) {
			return 1f;
		}

		float progress = (float) (age - onsetAge) / (fullAge - onsetAge);
		return progress * progress;
	}

	/**
	 * Whether someone aged {@code age} dies this year.
	 *
	 * <p>Draws nothing when the chance is zero. The draw is therefore a function of who is old
	 * enough to be at risk, which is itself a function of the year and the birth years — all
	 * reproducible, and all much cheaper than a roll per person per year.
	 */
	public boolean dies(int age, RandomSource random) {
		float chance = chance(age);

		if (chance <= 0f) {
			return false;
		}

		return chance >= 1f || random.nextFloat() < chance;
	}
}
