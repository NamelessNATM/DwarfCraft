package com.dwarfcraft.sim.population;

import com.dwarfcraft.sim.id.SiteId;

/**
 * What a pass can ask about the places in it, beyond their ids (§4.1).
 *
 * <p>Today that is one number. The site sweep's quota is a site's base minus the people already
 * tracked there, and the base — how many the settlement was founded to hold (§59.5) — is the one
 * fact about a settlement that the {@code site} work-list, which holds bare {@link SiteId}s, cannot
 * carry.
 *
 * <p><b>A read surface, not the pool.</b> {@link PopulationPoolData} is the statistical layer and
 * is mutable, resident, and world-scale; a region catching up on a worker thread holds no part of it
 * and must not (§S4.5). What both tiers can answer is how large the places they hold were founded,
 * so that is what this asks, and each tier answers from what it has: a region from its own site
 * drafts, the world from the pool.
 *
 * <p>An unknown site answers zero, which is also the base of a site nobody established — a
 * quota of {@code 0 − tracked} floors at zero (§4.1), so a scope that cannot see a place simply
 * never books anybody into it.
 */
public interface Settlements {
	/** How many people {@code site} was founded to hold. Zero for a site this scope does not know. */
	int base(SiteId site);

	/** A scope that knows of no settlements. What a tier with no places answers, rather than a null. */
	static Settlements none() {
		return site -> 0;
	}
}
