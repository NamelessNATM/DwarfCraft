package com.dwarfcraft.sim.value;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.Optional;

/**
 * What a race template says about one value: the strength every civ of that race holds it at, and
 * optionally the band the strength is instead drawn from (§S3.1.1).
 *
 * <p><b>The absent range is the mechanism, not a special case.</b> A value with no range is a
 * racial constant — every civilization of that people agrees about it — and a value with one is
 * per-civ character. That is one field with an absent state and it is deliberately not a base plus
 * an {@code is_rolled} boolean: two fields can disagree, and the pair where the flag is set and the
 * band is missing has no meaning anybody chose.
 *
 * <p>{@link #base} is the value when no range is declared, and the centre the range is authored
 * around when one is. It is required to lie inside its own range: a base outside the band it is
 * drawn from is a number that can never be produced and never read, which is data with no state
 * behind it rather than a tuning choice.
 *
 * <p>Both ends and the base sit on {@link ValueStrength}'s scale, checked here where they enter.
 * Nothing rolls against this record yet — the single RNG call the civ mint makes belongs to the
 * mint, not to the declaration it reads.
 *
 * @param base the strength when no range is declared, and the value the range is authored around
 * @param range the band a civ's strength is drawn across, absent when this value is a racial
 *        constant
 */
public record ValueDeclaration(int base, Optional<Range> range) {
	public static final Codec<ValueDeclaration> CODEC =
			RecordCodecBuilder.create(instance -> instance.group(
					Codec.INT.fieldOf("base").forGetter(ValueDeclaration::base),
					Range.CODEC.optionalFieldOf("range").forGetter(ValueDeclaration::range))
					.apply(instance, ValueDeclaration::new));

	public ValueDeclaration {
		Objects.requireNonNull(range, "range");
		ValueStrength.require(base, "a value declaration's base");

		if (range.isPresent() && !range.get().holds(base)) {
			throw new IllegalArgumentException("a value declared with base " + base + " is drawn "
					+ "from " + range.get() + ", which does not contain it; the base is the value "
					+ "the band is authored around, and one outside it can never be produced");
		}
	}

	/** A racial constant: every civilization of this people holds the value at {@code base}. */
	public ValueDeclaration(int base) {
		this(base, Optional.empty());
	}

	/** Per-civ character: the strength is drawn across {@code min..max}, inclusive at both ends. */
	public ValueDeclaration(int base, int min, int max) {
		this(base, Optional.of(new Range(min, max)));
	}

	@Override
	public String toString() {
		return range.map(band -> base + " in " + band).orElseGet(() -> String.valueOf(base));
	}

	/**
	 * The band a civ's strength is drawn across, inclusive at both ends.
	 *
	 * <p>A band of zero width is legal and means the same thing as no band at all — a pack narrowing
	 * a range to a point has not written a broken file, and refusing it would make an edit that
	 * converges on one value fail at the last step.
	 */
	public record Range(int min, int max) {
		public static final Codec<Range> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("min").forGetter(Range::min),
				Codec.INT.fieldOf("max").forGetter(Range::max))
				.apply(instance, Range::new));

		public Range {
			ValueStrength.require(min, "a value range's lower bound");
			ValueStrength.require(max, "a value range's upper bound");

			if (min > max) {
				throw new IllegalArgumentException("value range " + min + ".." + max + " is "
						+ "inverted; the two ends are what a civ's strength is drawn across, and "
						+ "there is nothing to draw between them");
			}
		}

		public boolean holds(int strength) {
			return strength >= min && strength <= max;
		}

		/** How many strengths are in the band. Never zero: a one-value band has width one. */
		public int width() {
			return max - min + 1;
		}

		@Override
		public String toString() {
			return min + ".." + max;
		}
	}
}
