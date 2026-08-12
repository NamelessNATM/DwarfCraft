package com.dwarfcraft.sim.value;

import java.util.Locale;

/**
 * One rung of §E4's chain: civilization baseline, cultural identity, belief system, personal
 * profile.
 *
 * <p><b>{@link #BELIEF} is reserved and empty, and that is the point of it existing now.</b>
 * Religion is not designed, so nothing in the game builds a populated belief profile yet — but a
 * chain built three-deep and opened up later would move every tier above the insertion point, which
 * means every resolution path that already shipped. Reserving the slot costs a pass-through in the
 * walk and one empty profile per chain; inserting it later costs a re-read of every consumer. The
 * tier is live, not decorative: a profile placed here resolves exactly as any other tier's would,
 * which is what {@code ValueResolutionTest} asserts rather than assumes.
 *
 * <p>No tier claims completeness, unlike {@link com.dwarfcraft.sim.ethics.EthicTier#CIV}. Ethics
 * needs a complete baseline because its fallback, NOT_APPLICABLE, reads the same whether the world
 * has no opinion or the data has a hole. Values fall through to
 * {@link ValueStrength#NEUTRAL}, which is an answer in its own right — indifference — so a sparse
 * civ profile is a civilization that cares about a few things, not a broken table.
 *
 * <p>Ethics has no religion tier at all (§E1.4). Faith shapes what a figure cares about, not what
 * their society criminalises, and the two chains differ here on purpose.
 */
public enum ValueTier {
	/** Loaded from data. The bottom of the walk; sparse, like the rest. */
	CIV,

	/** Sparse. Drifts from the baseline over time (§E9.5). */
	CULTURE,

	/**
	 * Reserved for religion and empty everywhere until it is designed (§E4). A belief system will
	 * carry a profile over the loaded value types, generated per religion.
	 */
	BELIEF,

	/** The figure's own profile, derived rather than stored (§E5). */
	PERSONAL;

	/** For tooltips and command output — a resolution says which tier answered (legibility). */
	public String translationKey() {
		return "dwarfcraft.value_tier." + name().toLowerCase(Locale.ROOT);
	}
}
