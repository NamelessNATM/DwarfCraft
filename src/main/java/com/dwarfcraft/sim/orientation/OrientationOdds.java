package com.dwarfcraft.sim.orientation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * How a people's interest is distributed, per {@link Attraction} axis: datapack content, declared
 * by a race and read only by {@link Orientations} (§C1).
 *
 * <p>Race data rather than a constant because it is a statement about a people and not about the
 * world — DF states it per caste of every creature, and a race whose members mostly pair within
 * their own sex is a legal people to ship rather than a special case to write into Java.
 *
 * <p>Weights, not percentages. A pack that writes 5/5/90 and one that writes 1/1/18 declare the
 * same people, nothing has to sum to a hundred, and a typo that does not sum to a hundred is not a
 * silently different distribution. Zero on a bucket removes it outright.
 */
public record OrientationOdds(Split towardSameSex, Split towardOtherSex) {
	/**
	 * DF's dwarf figures, and what a race declaring nothing gets (§C1).
	 *
	 * <p>Documented rather than tuned: it is the shape of a population that mostly pairs across
	 * sexes without doing so universally, and the same-sex axis is not the other axis mirrored —
	 * most of a people is uninterested there, a fifth takes lovers and does not marry, and a
	 * twentieth marries. A pack that wants a different people says so in its own file; a pack that
	 * says nothing gets this rather than a world where orientation quietly does not vary.
	 */
	public static final OrientationOdds DEFAULT =
			new OrientationOdds(new Split(75, 20, 5), new Split(5, 5, 90));

	public static final Codec<OrientationOdds> CODEC = RecordCodecBuilder.create(instance ->
			instance.group(
					Split.CODEC.optionalFieldOf(Attraction.SAME_SEX.key(), DEFAULT.towardSameSex())
							.forGetter(OrientationOdds::towardSameSex),
					Split.CODEC.optionalFieldOf(Attraction.OTHER_SEX.key(), DEFAULT.towardOtherSex())
							.forGetter(OrientationOdds::towardOtherSex))
					.apply(instance, OrientationOdds::new));

	public OrientationOdds {
		Objects.requireNonNull(towardSameSex, "towardSameSex");
		Objects.requireNonNull(towardOtherSex, "towardOtherSex");
	}

	/** The distribution this people's interest on {@code axis} is drawn from. */
	public Split on(Attraction axis) {
		return switch (Objects.requireNonNull(axis, "axis")) {
			case SAME_SEX -> towardSameSex;
			case OTHER_SEX -> towardOtherSex;
		};
	}

	@Override
	public String toString() {
		return "same " + towardSameSex + ", other " + towardOtherSex;
	}

	/**
	 * The three-way split on one axis.
	 *
	 * <p>All three weights are required once an axis is declared at all. Defaulting a bucket would
	 * mean a pack writing {@code {"marry": 100}} had said something about the other two, and what it
	 * had said would depend on which default it inherited — whereas a pack that wants a bucket gone
	 * writes a zero and can see that it did.
	 */
	public record Split(int uninterested, int romance, int marry) {
		public static final Codec<Split> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("uninterested").forGetter(Split::uninterested),
				Codec.INT.fieldOf("romance").forGetter(Split::romance),
				Codec.INT.fieldOf("marry").forGetter(Split::marry))
				.apply(instance, Split::new));

		public Split {
			if (uninterested < 0 || romance < 0 || marry < 0) {
				throw new IllegalArgumentException("negative orientation weight in " + uninterested
						+ "/" + romance + "/" + marry + "; weights are shares of a people");
			}

			if (uninterested + romance + marry <= 0) {
				throw new IllegalArgumentException("orientation weights are all zero; a split with "
						+ "no weight in it describes no members of the people at all, and there is "
						+ "no answer to draw for a figure of one");
			}
		}

		/** The weight on {@code interest}, which may be zero: nobody is drawn into that bucket. */
		public int weight(Interest interest) {
			return switch (Objects.requireNonNull(interest, "interest")) {
				case UNINTERESTED -> uninterested;
				case ROMANCE -> romance;
				case MARRY -> marry;
			};
		}

		/** The denominator. Validated positive, so a draw against it is a real draw. */
		public int total() {
			return uninterested + romance + marry;
		}

		/**
		 * The bucket {@code draw} lands in, where {@code draw} is in {@code [0, total())}. Walks
		 * {@link Interest} in declaration order, so the same draw and the same weights give the same
		 * answer on every machine and in every version — the order is part of the derivation.
		 */
		public Interest pick(int draw) {
			if (draw < 0 || draw >= total()) {
				throw new IllegalArgumentException("draw " + draw + " outside 0.." + total());
			}

			int remaining = draw;

			for (Interest interest : Interest.values()) {
				remaining -= weight(interest);

				if (remaining < 0) {
					return interest;
				}
			}

			throw new IllegalStateException("weights " + this + " did not cover draw " + draw);
		}

		@Override
		public String toString() {
			return uninterested + "/" + romance + "/" + marry;
		}
	}
}
