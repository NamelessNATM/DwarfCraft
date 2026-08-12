package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.region.RegionStorage;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * Region storage wired to a real {@link PopulationPoolData}, so that a mint's debit lands somewhere
 * a test can count.
 *
 * <p>The counting stub next door proves the debit was <em>called</em>. This proves it was
 * <em>paid</em>: the pool refuses to go below zero, so a mint from a site with nobody left fails
 * here rather than quietly inventing a person.
 */
public final class PooledRegionStorage implements RegionStorage {
	private final PopulationPoolData pools;

	public PooledRegionStorage(PopulationPoolData pools) {
		this.pools = Objects.requireNonNull(pools, "pools");
	}

	public PopulationPoolData pools() {
		return pools;
	}

	@Override
	public void debitPopulation(SiteId site, Identifier race) {
		pools.debit(site, race, 1);
	}
}
