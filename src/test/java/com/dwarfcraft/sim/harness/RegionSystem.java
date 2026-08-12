package com.dwarfcraft.sim.harness;

/**
 * A simulation system under test, ticked once per region.
 *
 * <p>Systems declare how often they run rather than being called every tick: the harness fires them
 * on their own interval, staggered per region, exactly as the real tiered scheduler must. A system
 * that wants to run every tick says so and pays for it — there is no ambient per-tick callback.
 *
 * <p>A firing that lands on an unloaded region is dropped, not queued. Systems therefore cannot
 * assume they ticked last interval, and must not derive elapsed time from "how many times was I
 * called".
 */
public interface RegionSystem {
	/** Identifies the system in scheduling order and failure messages. */
	String name();

	/** Ticks between firings for a given region. Must be at least 1. */
	long tickInterval();

	/** Runs the system for one region at {@code tick}. The region is loaded. */
	void tick(HeadlessRegion region, long tick);
}
