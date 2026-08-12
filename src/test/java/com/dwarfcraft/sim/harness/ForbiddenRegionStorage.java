package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.region.RegionStorage;

import net.minecraft.resources.Identifier;

import org.opentest4j.AssertionFailedError;

/**
 * Region storage that fails the test on contact.
 *
 * <p>Hand this to anything claiming it never touches region-scoped state, then exercise the claim.
 * A future change that quietly adds a "just load the region and ask" fallback to a read path fails
 * here instead of in profiling — which is where a hidden region load actually shows up, months
 * later, as a stall on a tooltip.
 *
 * <p>It throws {@link AssertionFailedError} rather than a checked or runtime exception on purpose:
 * a caller with a {@code catch (Exception)} around it cannot swallow the failure.
 */
public final class ForbiddenRegionStorage implements RegionStorage {
	public static final ForbiddenRegionStorage INSTANCE = new ForbiddenRegionStorage();

	private ForbiddenRegionStorage() {
	}

	@Override
	public void debitPopulation(SiteId site, Identifier race) {
		throw new AssertionFailedError("touched region storage: debitPopulation("
				+ site.display() + ", " + race + ")");
	}
}
