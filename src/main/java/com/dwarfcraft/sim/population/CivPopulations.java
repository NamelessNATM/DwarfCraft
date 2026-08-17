package com.dwarfcraft.sim.population;

import com.dwarfcraft.sim.id.CivId;

/**
 * How many people live in the pools a civilization owns (§S3.6.1) — the second term of the
 * dissolution predicate, asked rather than assumed.
 *
 * <p><b>Every scope in this build answers zero, and that is a fact about the world rather than a
 * stub.</b> {@link PopulationPoolData} is keyed by {@link com.dwarfcraft.sim.id.SiteId} and nothing
 * maps a site to a civilization: no pass founds a civ-owned site (§S3.5, blocked at T3.1b), so no
 * civilization owns a pool for this to count. The term is still in the predicate because §S3.6.1 has
 * two conjuncts and a predicate that silently has one is a predicate somebody has to rediscover the
 * missing half of — the day a civilization owns a settlement, what changes is the implementation
 * handed to the pass and not the rule it evaluates.
 *
 * <p><b>A sum rather than a per-pool test, and the two are the same answer.</b> §S3.6.1 reads "every
 * owned population counts zero"; a pool cannot hold a negative headcount ({@link PopulationPoolData}
 * refuses one at every write and at load), so zero pools summing to zero and every pool counting zero
 * cannot disagree. The equivalence is provable, which is why the cheaper shape is the one asked for.
 *
 * <p>A read surface and not the pool, for the reason {@link Settlements} is one: the statistical
 * layer is world-resident and a region catching up on a worker holds no part of it (§S4.5). What both
 * tiers can answer is a number.
 */
public interface CivPopulations {
	/**
	 * How many people live in the pools {@code civ} owns. Zero for a civilization that owns none,
	 * which is also what a scope that cannot see its pools answers.
	 */
	int ownedBy(CivId civ);

	/** A scope over no owned pools. What every tier answers today, rather than a null. */
	static CivPopulations none() {
		return civ -> 0;
	}
}
