package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

/**
 * The one route from global records into region-scoped state.
 *
 * <p>Everything declared here is expensive and may be unavailable: a call can load a region, run
 * its generation pass, hit disk, or block. That is why it is an interface with a single obvious
 * implementation rather than a static call — the seam exists so that code which must never touch
 * region storage provably does not, and so that a test can hand over an implementation that fails
 * on contact.
 *
 * <p><b>Resolution never calls anything here (§S2.3).</b> Resolving an id must not trigger a region
 * load, so the global ledger's read path holds no reference into this interface and its methods
 * take no parameter that leads back to one.
 */
public interface RegionStorage {
	/**
	 * Debits one person of {@code race} from the statistical population of {@code site}, because
	 * they have just been minted as a figure (§S3.4). Minting and debiting are one operation: the
	 * headcount is conserved, so an aggregate summing both tiers stays correct across the transfer.
	 *
	 * <p>The race is the minted figure's own, read from its record rather than supplied beside it —
	 * pools are keyed by race, and a race passed independently could name a pool the figure never
	 * belonged to.
	 */
	void debitPopulation(SiteId site, Identifier race);
}
