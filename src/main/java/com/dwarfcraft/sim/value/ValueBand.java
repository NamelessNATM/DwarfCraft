package com.dwarfcraft.sim.value;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * One threshold band of the value scale — the unit prose is written against (§E8).
 *
 * <p>A band is a closed range of strengths that read the same in a sentence. It exists because the
 * scale is a tuning constant (§E9.3) and prose is not: a template bank keyed on the number would
 * have to be rewritten the day {@link ValueStrength#EXTENT} moves, while a bank keyed on bands only
 * needs the bands re-cut. Whoever retunes the scale edits {@code value_band}; nobody re-reads 33
 * files of English.
 *
 * <p>Bounds are inclusive at both ends and validated here, where they enter. A band running off the
 * scale would leave a strength that resolution can produce and prose cannot describe, which is the
 * one failure {@link ValueProse} is not allowed to have.
 *
 * <p>Nothing about a band is a severity, a weight, or an order anything mechanical may read. It is a
 * bucket for a sentence; {@link ValueProse} is its only consumer (§E4).
 */
public record ValueBand(Identifier id, int min, int max) {
	public ValueBand {
		Objects.requireNonNull(id, "id");
		ValueStrength.require(min, id + "'s lower bound");
		ValueStrength.require(max, id + "'s upper bound");

		if (min > max) {
			throw new IllegalArgumentException(id + " runs from " + min + " to " + max
					+ ", which is empty; a band describes at least one strength (§E8)");
		}
	}

	/** The codec for the file declaring {@code id}. The id is the filename, never the body. */
	public static Codec<ValueBand> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("min").forGetter(ValueBand::min),
				Codec.INT.fieldOf("max").forGetter(ValueBand::max))
				.apply(instance, (min, max) -> new ValueBand(id, min, max)));
	}

	public boolean contains(int strength) {
		return strength >= min && strength <= max;
	}

	/**
	 * Whether this is the band a figure with no feeling either way lands in. Silence is defined by
	 * where {@link ValueStrength#NEUTRAL} falls rather than by a flag in the file, so a pack cannot
	 * declare two silent bands, nor make the band that holds indifference speak.
	 */
	public boolean isSilent() {
		return contains(ValueStrength.NEUTRAL);
	}

	/** For tooltips and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.value_band." + id.getNamespace() + "." + id.getPath();
	}

	@Override
	public String toString() {
		return id + " [" + min + ".." + max + "]";
	}
}
