package com.dwarfcraft.sim.gene;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * One heritable trait as a race declares it: the band its values lie in, and how a child's value is
 * arrived at from two parents' (§6, §D1).
 *
 * <p><b>The declaration is the gene pool.</b> DF rolls a parentless figure's appearance against its
 * civilisation's abstract population and falls back to an unbounded roll when there is none. Here
 * the statistical population is empty world-wide and permanently so (§7), which would make the
 * unbounded fallback the only live path and give every quota-minted figure a random appearance
 * rather than a plausibly racial one. So the range on this record is the distribution a parentless
 * figure is drawn from, and the poolless case never arises.
 *
 * <p>Values are unsigned bytes, {@code 0..}{@value #MAX_VALUE}. That is the width the blend and
 * allele models store a child's genes at, so a range declared wider would be a band whose upper
 * half silently wrapped — a people whose darkest beards came out lightest, several systems away
 * from the file that said so.
 *
 * <p><b>A band of zero width is legal here,</b> unlike the age band a race declares beside it. A
 * people whose beards are all one colour is a statement a pack may want to make, and a trait fixed
 * at one value still mixes and still renders; an age band with no width, by contrast, hands every
 * member of a people the same year of death, which is the pre-rolled span §A7.1 refuses.
 *
 * <p>What the number <em>means</em> is not this record's business. A colour trait indexes a
 * palette, a shape trait selects a model variant, and both are read downstream by whatever consumes
 * that trait id. Keeping the meaning out is what lets a pack add a trait without touching Java.
 *
 * @param min the lowest value anybody of this people carries
 * @param max the highest, which may equal {@code min}
 * @param mixing how two parents' values combine into a child's
 */
public record Trait(int min, int max, Mixing mixing) {
	/** The widest value a gene carries: genes are stored as unsigned bytes by both models. */
	public static final int MAX_VALUE = 255;

	/**
	 * {@code mixing} defaults rather than being required, because a pack that does not mention it is
	 * describing the ordinary case — a trait that blends — and the allele models exist for the pack
	 * that goes looking for them.
	 */
	public static final Codec<Trait> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("min").forGetter(Trait::min),
			Codec.INT.fieldOf("max").forGetter(Trait::max),
			Mixing.CODEC.optionalFieldOf("mixing", Mixing.BLEND).forGetter(Trait::mixing))
			.apply(instance, Trait::new));

	public Trait {
		Objects.requireNonNull(mixing, "mixing");

		if (min < 0 || max > MAX_VALUE) {
			throw new IllegalArgumentException("trait range " + min + ".." + max + " outside 0.."
					+ MAX_VALUE + "; a gene is stored as an unsigned byte, so a value outside that "
					+ "band would wrap rather than be refused");
		}

		if (max < min) {
			throw new IllegalArgumentException("trait range " + min + ".." + max + " is inverted; "
					+ "the two ends are the band a parentless figure's value is drawn across, and "
					+ "there is nothing to draw between them");
		}
	}

	/** A blending trait: the case a race file that says nothing about mixing declares. */
	public Trait(int min, int max) {
		this(min, max, Mixing.BLEND);
	}

	/** How many values are in the band. Never zero: a one-value band has width one. */
	public int width() {
		return max - min + 1;
	}

	/**
	 * The value {@code draw} lands on, where {@code draw} is in {@code [0, width())}. Here rather
	 * than at the mixer so that the parentless roll and anything else drawing across this band
	 * cannot disagree about whether the ends are included. Both are.
	 */
	public int at(int draw) {
		if (draw < 0 || draw >= width()) {
			throw new IllegalArgumentException("draw " + draw + " outside 0.." + width());
		}

		return min + draw;
	}

	/** Whether {@code value} is one this people carries. */
	public boolean holds(int value) {
		return value >= min && value <= max;
	}

	@Override
	public String toString() {
		return min + "-" + max + " " + mixing.getSerializedName();
	}
}
