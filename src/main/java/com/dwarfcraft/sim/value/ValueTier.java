package com.dwarfcraft.sim.value;

import java.util.Locale;

/**
 * One rung of §E4's chain: the entity a figure belongs to, their cultural identity, their personal
 * profile.
 *
 * <p><b>Three tiers, and {@link #ENTITY} is one slot rather than one per kind of thing to belong
 * to.</b> A civilization fills it today; a religion or a military unit fills the same slot when
 * either exists, because what a figure belongs to is read off
 * {@code Figure.primaryEntity} at query time and this tier is whatever that id resolves to. The
 * chain does not deepen when an entity kind is added, which is what makes adding one cheap.
 *
 * <p><b>There was a fourth tier and it has been retired.</b> BELIEF was reserved for religion on the
 * argument that inserting a tier later would move every resolution path above it. That argument was
 * sound about a chain where religion needed a rung of its own, and religion does not: it is an
 * entity, it goes in the entity slot, and the tier it would have occupied was built, traversed and
 * empty in every chain the game ever assembled. Retiring it now costs a rename; retiring it after
 * religion had populated it would have cost a migration.
 *
 * <p>No tier claims completeness, unlike {@link com.dwarfcraft.sim.ethics.EthicTier#CIV}. Ethics
 * needs a complete baseline because its fallback, NOT_APPLICABLE, reads the same whether the world
 * has no opinion or the data has a hole. Values fall through to
 * {@link ValueStrength#NEUTRAL}, which is an answer in its own right — indifference — so a sparse
 * entity profile is an entity that cares about a few things, not a broken table.
 *
 * <p>Ethics does not resolve through an entity slot and has no religion tier at all (§E1.4). Faith
 * shapes what a figure cares about, not what their society criminalises, and the two chains differ
 * here on purpose.
 */
public enum ValueTier {
	/**
	 * What the figure's primary entity holds. Loaded from data for a civilization, whose profile is
	 * derived from its id (§S3.1.2); sparse, like the rest. The bottom of the walk.
	 */
	ENTITY,

	/** Sparse. Drifts from the baseline over time (§E9.5). */
	CULTURE,

	/** The figure's own profile, derived rather than stored (§E5). */
	PERSONAL;

	/** For tooltips and command output — a resolution says which tier answered (legibility). */
	public String translationKey() {
		return "dwarfcraft.value_tier." + name().toLowerCase(Locale.ROOT);
	}
}
