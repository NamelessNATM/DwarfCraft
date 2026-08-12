package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.skeleton.Skeleton;

import java.util.Objects;

/**
 * Builds one region into a scratch buffer (§S4.5). Runs on a worker thread; touches nothing global.
 *
 * <p>Look at what this method can reach: a position, a seed, and the immutable {@link Skeleton}.
 * There is no level, no ledger, no {@link RegionStorage} and no server. A generation pass therefore
 * cannot read mutable global state or write anything at all, which is what makes running many of
 * them at once safe without a lock, and what makes the result a pure function of its inputs
 * (§S4.1).
 *
 * <p>The seed is passed in rather than derived here on purpose: honouring a pin means reading
 * {@code RegionSeedData}, which is level state and server-thread only (§S5.2). The server thread
 * resolves the seed and hands the worker a number.
 *
 * <p>Every draw happens inside a scope rooted on that seed (§S5.3), so generating a region
 * mid-session cannot perturb any other stream, and regenerating it later reproduces it exactly
 * regardless of what has happened in between or which worker ran it.
 */
public final class RegionGenerator {
	private RegionGenerator() {
	}

	/**
	 * Generates {@code pos} and freezes the result. Pure: same inputs, same region, any thread.
	 *
	 * <p>{@code owed} is the years this pass has to run (§S7.1), read from the persisted baseline on
	 * the server thread and handed over like the seed. A region re-entered after eviction is handed
	 * the years since it was last simulated, never its whole history — the worker has no way to
	 * discover that for itself, which is deliberate: it is the number that would be wrong.
	 */
	public static GeneratedRegion generate(RegionPos pos, long regionSeed, Skeleton skeleton,
			CatchUpSpan owed) {
		return generate(pos, regionSeed, skeleton, owed, RegionTables.NONE);
	}

	/**
	 * As above, against the datapack tables the server resolved for this pass (§S10.3).
	 *
	 * <p>Without them a region is founded with no settlements and nobody in it. That is the honest
	 * result for a world whose packs ship no peoples, and it is why the tables are a parameter: a
	 * worker reaching a loader for them would be reading a table another thread can swap.
	 */
	public static GeneratedRegion generate(RegionPos pos, long regionSeed, Skeleton skeleton,
			CatchUpSpan owed, RegionTables tables) {
		return generate(pos, regionSeed, skeleton, owed, tables, AnnualPass.standard());
	}

	/**
	 * As above, with the annual pass supplied rather than taken from {@link AnnualPass#standard()}.
	 *
	 * <p>The pass is a parameter and not a lookup so that what a region's history consists of is
	 * decided by the caller once, not discovered by a worker from static state (which two workers
	 * could then see differently).
	 */
	public static GeneratedRegion generate(RegionPos pos, long regionSeed, Skeleton skeleton,
			CatchUpSpan owed, RegionTables tables, AnnualPass pass) {
		Objects.requireNonNull(pos, "pos");
		Objects.requireNonNull(skeleton, "skeleton");
		Objects.requireNonNull(owed, "owed");
		Objects.requireNonNull(tables, "tables");
		Objects.requireNonNull(pass, "pass");

		RegionScratch scratch = new RegionScratch(pos, pos.id(skeleton.worldSeed()),
				skeleton.isCivilized(pos), tables);

		try (RandomScope region = RandomScope.root(regionSeed, pos.toString())) {
			if (scratch.isCivilized()) {
				// A region outside the civilized extent is skipped outright: it is ordinary
				// Minecraft and has no history to run.

				// Founding is a sibling stream of the years rather than part of the first one
				// (§S5.3), so a region re-entered owing years 301..450 founds the same settlements
				// it founded the first time — and a change to how many years a pass runs cannot
				// move the map underneath them.
				try (RandomScope sites = region.push("sites")) {
					RegionSites.found(scratch, skeleton, sites.random());
				}

				pass.run(scratch, region, owed);
			}
		}

		if (!owed.isEmpty()) {
			// The years were run — by nothing, so far, but they were run. Recording that is what
			// stops the next re-entry running them again from a baseline of zero (§S6.4).
			scratch.recordSimulatedTo(owed.toYear());
		}

		return scratch.freeze();
	}
}
