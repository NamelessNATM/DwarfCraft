package com.dwarfcraft.sim.value;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded band, checked at load to tile the scale exactly once (§E7).
 *
 * <p><b>The tiling is the whole point of this class.</b> {@link ValueProse} promises the same thing
 * §E6 promises — it answers for any strength resolution can produce — and it keeps that promise by
 * asking here. A gap would be a strength with no band, a silence indistinguishable from
 * indifference; an overlap would be a strength with two, and which sentence a figure got would
 * depend on map order. Both are load failures naming the strength, because by the time prose is
 * asked for there is no one left to attribute the bad file to.
 *
 * <p>Exactly one band contains {@link ValueStrength#NEUTRAL} and that band is silent — a
 * consequence of the tiling rather than a second rule. At least one other band must exist, since a
 * single band spanning the scale is a table in which nobody ever says anything about anything, which
 * is a broken pack rather than a taciturn world (compare {@link Values}).
 *
 * <p>Bands carry no order beyond their bounds. Sorting here is by {@code min} so that command output
 * and failure messages read from disdain to regard; nothing resolves by index.
 */
public final class ValueBands {
	private final List<ValueBand> bands;
	private final ValueBand silent;

	private ValueBands(List<ValueBand> bands, ValueBand silent) {
		this.bands = List.copyOf(bands);
		this.silent = silent;
	}

	/** The table over {@code bands}, or an exception naming the first strength they get wrong. */
	public static ValueBands of(Map<Identifier, ValueBand> bands) {
		Objects.requireNonNull(bands, "bands");

		if (bands.isEmpty()) {
			throw new IllegalArgumentException("no value bands loaded; prose is the one confirmed "
					+ "consumer of value strength (§E4) and it has nothing to key on");
		}

		List<ValueBand> sorted = new ArrayList<>(bands.values());
		sorted.sort((left, right) -> Integer.compare(left.min(), right.min()));

		int expected = ValueStrength.MIN;

		for (ValueBand band : sorted) {
			if (band.min() != expected) {
				throw new IllegalArgumentException(band + (band.min() > expected
						? " leaves strength " + expected + " in no band"
						: " covers strength " + band.min() + " a second time")
						+ "; bands must tile " + ValueStrength.MIN + ".." + ValueStrength.MAX
						+ " exactly once (§E8)");
			}

			expected = band.max() + 1;
		}

		if (expected != ValueStrength.MAX + 1) {
			throw new IllegalArgumentException("value bands stop at " + (expected - 1) + " and leave "
					+ expected + ".." + ValueStrength.MAX + " in no band (§E8)");
		}

		if (sorted.size() == 1) {
			throw new IllegalArgumentException(sorted.getFirst() + " is the only band and it holds "
					+ "indifference, so every figure is silent about everything; that is a pack with "
					+ "no prose rather than a world without opinions");
		}

		return new ValueBands(sorted, sorted.stream().filter(ValueBand::isSilent).findFirst()
				.orElseThrow(() -> new IllegalStateException("a tiled scale contains "
						+ ValueStrength.NEUTRAL)));
	}

	/**
	 * The band {@code strength} falls in. Total over the scale by construction, which is what lets
	 * {@link ValueProse} never fail.
	 */
	public ValueBand band(int strength) {
		ValueStrength.require(strength, "a strength being described");

		for (ValueBand band : bands) {
			if (band.contains(strength)) {
				return band;
			}
		}

		throw new IllegalStateException(strength + " fell through a tiled scale");
	}

	/** The band holding {@link ValueStrength#NEUTRAL}. Prose for it is a load failure. */
	public ValueBand silent() {
		return silent;
	}

	public Optional<ValueBand> band(Identifier id) {
		return bands.stream().filter(band -> band.id().equals(id)).findFirst();
	}

	/** Every band, weakest strength first. */
	public List<ValueBand> bands() {
		return bands;
	}

	/** Every band a template bank must cover: all of them but the silent one. */
	public List<Identifier> spoken() {
		return bands.stream().filter(band -> !band.isSilent()).map(ValueBand::id).toList();
	}

	public int size() {
		return bands.size();
	}
}
