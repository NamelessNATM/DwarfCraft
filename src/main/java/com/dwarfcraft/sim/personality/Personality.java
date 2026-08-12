package com.dwarfcraft.sim.personality;

import java.util.Arrays;
import java.util.Objects;

/**
 * One figure's temperament: a value in {@link Facet#MIN}..{@link Facet#MAX} on every facet.
 *
 * <p><b>Never persisted (§S8.2).</b> There is no codec for this class and there must not be one.
 * Personality is the largest per-figure cost in the reference implementation — 43% of its world
 * file — and it is a pure function of the figure's own identity, so storing it buys nothing and
 * costs the majority of the ledger. It is produced by {@link Personalities#derive} at realisation
 * and dropped with the instance.
 *
 * <p>Immutable, and deliberately without a public constructor taking values: a personality that
 * someone assembled by hand would be one the derivation disagrees with, and the whole guarantee
 * here is that everybody who asks about a figure gets the same answer.
 */
public final class Personality {
	private final int[] values;

	Personality(int[] values) {
		if (values.length != Facet.values().length) {
			throw new IllegalArgumentException("expected " + Facet.values().length + " facets, got "
					+ values.length);
		}

		for (int i = 0; i < values.length; i++) {
			if (values[i] < Facet.MIN || values[i] > Facet.MAX) {
				throw new IllegalArgumentException(Facet.values()[i].key() + " is " + values[i]
						+ ", outside " + Facet.MIN + ".." + Facet.MAX);
			}
		}

		this.values = values.clone();
	}

	/** How strongly this figure sits on {@code facet}. */
	public int value(Facet facet) {
		return values[Objects.requireNonNull(facet, "facet").ordinal()];
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Personality personality && Arrays.equals(values, personality.values);
	}

	@Override
	public int hashCode() {
		return Arrays.hashCode(values);
	}

	@Override
	public String toString() {
		StringBuilder text = new StringBuilder("Personality[");

		for (Facet facet : Facet.values()) {
			if (facet.ordinal() > 0) {
				text.append(", ");
			}

			text.append(facet.key()).append('=').append(values[facet.ordinal()]);
		}

		return text.append(']').toString();
	}
}
