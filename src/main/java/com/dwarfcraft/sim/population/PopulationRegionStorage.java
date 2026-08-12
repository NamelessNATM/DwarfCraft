package com.dwarfcraft.sim.population;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.region.RegionStorage;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

import java.util.Objects;

/**
 * {@link RegionStorage} against the resident pools — the production half of the debit a mint takes
 * (§S3.4).
 *
 * <p>The interface allows an implementation that loads a region and hits disk; this one does not
 * need to, because the statistical layer is a few ints per site and is resident by design. That is
 * the point of {@link PopulationPoolData}'s residency: a mint must be able to debit its origin site
 * without a disk read on the path, and without loading the region that site sits in.
 *
 * <p>Built per use rather than held: it wraps already-loaded data, and caching one across ticks
 * would be caching world state (§S2).
 */
public final class PopulationRegionStorage implements RegionStorage {
	private final PopulationPoolData pools;

	public PopulationRegionStorage(PopulationPoolData pools) {
		this.pools = Objects.requireNonNull(pools, "pools");
	}

	/** The storage for {@code server}'s pools. Server thread only. */
	public static PopulationRegionStorage forServer(MinecraftServer server) {
		return new PopulationRegionStorage(PopulationPoolStorage.get(server));
	}

	/**
	 * One person of {@code race} leaves {@code site}'s headcount. Refuses rather than floors: a site
	 * that does not hold them cannot have them taken, and since the debit is what produces the
	 * figure, a refused debit means no figure either.
	 */
	@Override
	public void debitPopulation(SiteId site, Identifier race) {
		pools.debit(site, race, 1);
	}
}
