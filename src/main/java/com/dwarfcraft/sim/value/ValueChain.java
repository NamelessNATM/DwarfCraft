package com.dwarfcraft.sim.value;

import java.util.Locale;
import java.util.Objects;

/**
 * The four tiers of §E4 assembled for one figure, plus the table they were built against.
 *
 * <p>One entry point, unlike §E3's chain: values are personal (§E1.3), so there is no jurisdiction
 * to root a second walk at. A civilization does not have opinions about TRUTH that its members can
 * be judged against — it has a baseline its members inherit, and what any of them ends up caring
 * about is read from the figure down.
 *
 * <p><b>{@link ValueTier#BELIEF} is populated by nothing and traversed by everything.</b> Every
 * chain carries an empty belief profile today, so resolution walks through a tier that never
 * answers. That is the cost of the reservation, paid once here, in exchange for religion landing
 * later without moving a single resolution path above it.
 *
 * <p>The chain is a snapshot of the current contents of its tiers and holds no route to any of their
 * owners — no site, no region, no ledger. §E6 requires resolution to load nothing, and the cheapest
 * way to keep that true against future edits is for resolution to have nothing to load from.
 *
 * <p>Assembled per query, not flattened at mint (§E6): a figure minted in year 40 must answer with
 * their culture's year-300 profile.
 *
 * <p>{@code values} rides along because the walk's bottom is the table's business rather than the
 * chain's — an unregistered type is a different answer from an unheld one, and only {@link Values}
 * can tell them apart.
 */
public record ValueChain(Values values, ValueProfile civ, ValueProfile culture, ValueProfile belief,
		ValueProfile personal) {
	public ValueChain {
		Objects.requireNonNull(values, "values");
		requireTier(civ, ValueTier.CIV);
		requireTier(culture, ValueTier.CULTURE);
		requireTier(belief, ValueTier.BELIEF);
		requireTier(personal, ValueTier.PERSONAL);
	}

	/**
	 * A chain with nothing above the baseline: an undrifted culture, no religion, and a figure whose
	 * profile has not been generated yet.
	 */
	public static ValueChain of(Values values, ValueProfile civ) {
		return new ValueChain(values, civ, ValueProfile.empty(ValueTier.CULTURE),
				ValueProfile.empty(ValueTier.BELIEF), ValueProfile.empty(ValueTier.PERSONAL));
	}

	/**
	 * A chain for a figure of a culture, with the reserved belief tier empty — which is every chain
	 * the game builds today (§E4).
	 */
	public static ValueChain of(Values values, ValueProfile civ, ValueProfile culture,
			ValueProfile personal) {
		return new ValueChain(values, civ, culture, ValueProfile.empty(ValueTier.BELIEF), personal);
	}

	/** The profile at {@code tier}. */
	public ValueProfile profile(ValueTier tier) {
		return switch (Objects.requireNonNull(tier, "tier")) {
			case CIV -> civ;
			case CULTURE -> culture;
			case BELIEF -> belief;
			case PERSONAL -> personal;
		};
	}

	private static void requireTier(ValueProfile profile, ValueTier expected) {
		Objects.requireNonNull(profile, expected.name().toLowerCase(Locale.ROOT));

		if (profile.tier() != expected) {
			throw new IllegalArgumentException("a " + profile.tier() + " profile cannot sit in the "
					+ expected + " slot; the tier is what resolution reports as the answer's source "
					+ "(§E4)");
		}
	}
}
