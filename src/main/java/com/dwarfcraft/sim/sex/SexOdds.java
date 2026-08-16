package com.dwarfcraft.sim.sex;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * How a people's sexes are distributed: datapack content, declared by a race and read only by
 * {@link Sexes} (§C1b).
 *
 * <p>Race data rather than a constant for the reason {@link
 * com.dwarfcraft.sim.orientation.OrientationOdds} is: it is a statement about a people and not
 * about the world. A people that runs three males to a female is a legal thing to ship — DF's own
 * creature files skew it per caste — and shipping one should not require touching Java.
 *
 * <p>Weights, not percentages, as everywhere else a distribution is declared here. A pack that
 * writes 50/50 and one that writes 1/1 declare the same people, nothing has to sum to anything, and
 * a zero on one side removes it outright: a people with no males is a people whose line ends, which
 * is a pack's business to declare and not this record's to refuse.
 */
public record SexOdds(int male, int female) {
	/**
	 * The even split, and what a race declaring nothing gets (§C1b).
	 *
	 * <p>Stated as 1/1 rather than 50/50 to make it plain that these are weights: the two numbers
	 * are shares of a people, and the default is a people with no skew rather than a people whose
	 * skew happens to be measured in percent.
	 */
	public static final SexOdds DEFAULT = new SexOdds(1, 1);

	public static final Codec<SexOdds> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf(Sex.MALE.key()).forGetter(SexOdds::male),
			Codec.INT.fieldOf(Sex.FEMALE.key()).forGetter(SexOdds::female))
			.apply(instance, SexOdds::new));

	public SexOdds {
		if (male < 0 || female < 0) {
			throw new IllegalArgumentException("negative sex weight in " + male + "/" + female
					+ "; weights are shares of a people");
		}

		if (male + female <= 0) {
			throw new IllegalArgumentException("sex weights are both zero; a split with no weight "
					+ "in it describes no members of the people at all, and there is no answer to "
					+ "draw for a figure of one");
		}
	}

	/** The weight on {@code sex}, which may be zero: nobody of this people is drawn into it. */
	public int weight(Sex sex) {
		return switch (sex) {
			case MALE -> male;
			case FEMALE -> female;
		};
	}

	/** The denominator. Validated positive, so a draw against it is a real draw. */
	public int total() {
		return male + female;
	}

	/**
	 * The sex {@code draw} lands on, where {@code draw} is in {@code [0, total())}. Walks
	 * {@link Sex} in declaration order, so the same draw and the same weights give the same answer
	 * on every machine and in every version — the order is part of the derivation.
	 */
	public Sex pick(int draw) {
		if (draw < 0 || draw >= total()) {
			throw new IllegalArgumentException("draw " + draw + " outside 0.." + total());
		}

		int remaining = draw;

		for (Sex sex : Sex.values()) {
			remaining -= weight(sex);

			if (remaining < 0) {
				return sex;
			}
		}

		throw new IllegalStateException("weights " + this + " did not cover draw " + draw);
	}

	@Override
	public String toString() {
		return male + "/" + female;
	}
}
