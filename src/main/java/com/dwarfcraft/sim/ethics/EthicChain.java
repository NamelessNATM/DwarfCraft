package com.dwarfcraft.sim.ethics;

import java.util.Locale;
import java.util.Objects;

/**
 * The three tiers of §E3 assembled for one figure, plus the table they were built against.
 *
 * <p><b>One chain, two roots.</b> A jurisdiction is not given a chain of its own: it is this chain
 * read from {@link EthicTier#CULTURE} down, and a figure is the same chain read from
 * {@link EthicTier#PERSONAL} down. That is §E2's whole claim made structural — the law a site
 * enforces and the opinion a resident holds are the same data entered at different points, so a
 * figure whose personal stance is ACCEPTABLE inside a civ prescribing PUNISH_SERIOUS costs no
 * second table, no reconciliation, and no flag.
 *
 * <p>The chain is a snapshot of the current contents of its tiers and holds no route to any of
 * their owners — no site, no region, no ledger. §E6 requires resolution to load nothing, and the
 * cheapest way to keep that true against future edits is for resolution to have nothing to load
 * from.
 *
 * <p>Assembled per query, not flattened at mint (§E6): a figure minted in year 40 must answer with
 * their culture's year-300 stance. Cheap to build — three references — which is what makes "assemble
 * again" the right answer rather than a cached flattening that goes stale the first time a culture
 * drifts.
 *
 * <p>{@code ethics} rides along because the fallback is the table's, not the chain's: a chain whose
 * tiers all decline still has to answer, and {@link Ethics#notApplicable()} is what it answers with.
 */
public record EthicChain(Ethics ethics, EthicLayer civ, EthicLayer culture, EthicLayer personal) {
	public EthicChain {
		Objects.requireNonNull(ethics, "ethics");
		requireTier(civ, EthicTier.CIV);
		requireTier(culture, EthicTier.CULTURE);
		requireTier(personal, EthicTier.PERSONAL);
	}

	/**
	 * A chain with nothing above the baseline: an undrifted culture and a figure who has never
	 * hardened on anything, which is nearly everyone (§E5).
	 */
	public static EthicChain of(Ethics ethics, EthicLayer civ) {
		return new EthicChain(ethics, civ, EthicLayer.empty(EthicTier.CULTURE),
				EthicLayer.empty(EthicTier.PERSONAL));
	}

	/** A chain with a drifted culture and no personal overrides. */
	public static EthicChain of(Ethics ethics, EthicLayer civ, EthicLayer culture) {
		return new EthicChain(ethics, civ, culture, EthicLayer.empty(EthicTier.PERSONAL));
	}

	/** The layer at {@code tier}. */
	public EthicLayer layer(EthicTier tier) {
		return switch (Objects.requireNonNull(tier, "tier")) {
			case CIV -> civ;
			case CULTURE -> culture;
			case PERSONAL -> personal;
		};
	}

	private static void requireTier(EthicLayer layer, EthicTier expected) {
		Objects.requireNonNull(layer, expected.name().toLowerCase(Locale.ROOT));

		if (layer.tier() != expected) {
			throw new IllegalArgumentException("a " + layer.tier() + " layer cannot sit in the "
					+ expected + " slot; the tier decides what resolution reads it (§E2)");
		}
	}
}
