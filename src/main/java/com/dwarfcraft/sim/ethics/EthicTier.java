package com.dwarfcraft.sim.ethics;

import java.util.Locale;

/**
 * One rung of §E3's chain: civilization baseline, cultural identity, personal override.
 *
 * <p>There is no religion tier, and its absence is the design rather than an omission — a belief
 * system shapes what a figure cares about, not what their society criminalises (§E1.4). Values get
 * that tier (§E4); ethics do not.
 *
 * <p>{@link #complete} is the tier's own claim about its data, and only {@link #CIV} makes it. The
 * baseline is loaded whole and covers every registered trigger, which is what lets §E6's walk stop
 * being a search and start being a guarantee: a registered trigger has an answer before the
 * fallback is ever reached. The other two are sparse by design — a culture that drifted on nothing
 * and a figure who never hardened on anything both store nothing at all (§E5), and a tier claiming
 * completeness here would mean a layer per figure with a row per trigger, which is the storage
 * shape §E5 exists to avoid.
 */
public enum EthicTier {
	/** Loaded from data, complete over every registered trigger, and the root of both entry points. */
	CIV(true),

	/** Sparse. Drifts from the baseline over time; what drives the drift is History's (§E9.5). */
	CULTURE(false),

	/** Sparse and usually empty. Read only when the chain is rooted at a figure (§E2). */
	PERSONAL(false);

	private final boolean complete;

	EthicTier(boolean complete) {
		this.complete = complete;
	}

	/**
	 * Whether a layer at this tier must carry a stance for every registered trigger. True for
	 * {@link #CIV} alone; {@link EthicLayer} enforces it at construction rather than trusting it.
	 */
	public boolean complete() {
		return complete;
	}

	/** For tooltips and command output — a resolution says which tier answered (legibility). */
	public String translationKey() {
		return "dwarfcraft.ethic_tier." + name().toLowerCase(Locale.ROOT);
	}
}
