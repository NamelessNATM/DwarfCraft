package com.dwarfcraft.sim.value;

import java.util.Locale;
import java.util.Objects;

/**
 * The three tiers of §E4 assembled for one figure, plus the table they were built against.
 *
 * <p>One entry point, unlike §E3's chain: values are personal (§E1.3), so there is no jurisdiction
 * to root a second walk at. An entity does not have opinions about TRUTH that its members can be
 * judged against — it has a baseline its members inherit, and what any of them ends up caring about
 * is read from the figure down.
 *
 * <p><b>The entity tier is a slot, not a civilization.</b> Whatever the figure's primary entity
 * resolved to when the chain was assembled sits here — a civilization today, a religion or a
 * military unit when either can be belonged to. That is why there is no fourth rung: an entity kind
 * is a different occupant of this tier, never a tier of its own.
 *
 * <p>The chain is a snapshot of the current contents of its tiers and holds no route to any of their
 * owners — no site, no region, no ledger, and no {@code EntityId}. §E6 requires resolution to load
 * nothing, and the cheapest way to keep that true against future edits is for resolution to have
 * nothing to load from. It follows that a chain is worth exactly as much as the moment it was built
 * in: hold one past a reassignment and it answers with the affiliation the figure has left. Build it
 * per query — {@link ValueChains} is the only thing that should be building one at all.
 *
 * <p>Assembled per query, not flattened at mint (§E6): a figure minted in year 40 must answer with
 * their culture's year-300 profile.
 *
 * <p>{@code values} rides along because the walk's bottom is the table's business rather than the
 * chain's — an unregistered type is a different answer from an unheld one, and only {@link Values}
 * can tell them apart.
 */
public record ValueChain(Values values, ValueProfile entity, ValueProfile culture,
		ValueProfile personal) {
	public ValueChain {
		Objects.requireNonNull(values, "values");
		requireTier(entity, ValueTier.ENTITY);
		requireTier(culture, ValueTier.CULTURE);
		requireTier(personal, ValueTier.PERSONAL);
	}

	/**
	 * A chain with nothing above the baseline: an undrifted culture and a figure whose profile has
	 * not been generated yet.
	 */
	public static ValueChain of(Values values, ValueProfile entity) {
		return new ValueChain(values, entity, ValueProfile.empty(ValueTier.CULTURE),
				ValueProfile.empty(ValueTier.PERSONAL));
	}

	/** The profile at {@code tier}. */
	public ValueProfile profile(ValueTier tier) {
		return switch (Objects.requireNonNull(tier, "tier")) {
			case ENTITY -> entity;
			case CULTURE -> culture;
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
