package com.dwarfcraft.sim.region;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.history.WorldFounding;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.server.MinecraftServer;

/**
 * The lifecycle of the generation pipeline: build it when the world opens, tick it, flush it when
 * the world saves, and stop it when the server does.
 *
 * <p>Separate from {@link RegionDriver} so the driver has no lifecycle of its own to get wrong, and
 * separate from {@link RegionApproachTrigger} because asking for a region and building one are
 * different concerns — the trigger fires on approach whether or not anything is generating, and the
 * driver drains requests whether or not anyone moved.
 *
 * <p>Both listeners are on the same event and registered in order, so within one tick a region is
 * requested and then possibly handed out. That ordering is a small nicety rather than a
 * requirement: a request that misses this tick's submit is taken on the next one.
 *
 * <p>The driver lives on the overworld as a non-persistent attachment (§S6.1: it is derived state —
 * a worker pool and a resident set, both rebuilt on demand), which is what keeps it out of static
 * fields and tied to the world it belongs to.
 */
public final class RegionPipeline {
	private RegionPipeline() {
	}

	/** Registered once, at mod init. */
	public static void register() {
		ServerLifecycleEvents.SERVER_STARTED.register(RegionPipeline::startOnce);
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> save(server));
		ServerLifecycleEvents.SERVER_STOPPING.register(RegionPipeline::stop);
		ServerTickEvents.END_SERVER_TICK.register(RegionPipeline::tick);
	}

	/**
	 * The driver for {@code server}, or null before the world has opened. Server thread only.
	 *
	 * <p>Null rather than created-on-demand: a driver built outside {@link #start} would be built
	 * before the Skeleton exists, or on a thread that is not the one allowed to commit.
	 */
	public static RegionDriver driver(MinecraftServer server) {
		return server.overworld().getAttached(ModRegistries.REGION_PIPELINE);
	}

	/**
	 * Starts the pipeline for a world that has one to start, and does nothing otherwise. Server
	 * thread only.
	 *
	 * <p>Two callers and both are "the world is ready now": server start, for a world that arrives
	 * founded, and the end of an operator's pre-generation (§A13), for the one that did not. It is
	 * idempotent because those two are not exclusive — a world founded at startup passes through
	 * here once and must not build a second pool if anything asks again.
	 *
	 * <p>A world still waiting to be founded gets no pipeline at all: the driver reads the Skeleton
	 * and the world's age, and neither exists yet.
	 */
	public static void startOnce(MinecraftServer server) {
		if (driver(server) != null || WorldFounding.heldForOperator(server)) {
			return;
		}

		// After SkeletonStorage.generateOnce, which is registered earlier on the same event: the
		// pool reads the Skeleton, and a world creating its own on this start must have done so.
		RegionDriver driver = RegionDriver.forServer(server);
		server.overworld().setAttached(ModRegistries.REGION_PIPELINE, driver);
		DwarfCraft.LOGGER.info("Region pipeline started: {} workers, {} resident slots",
				RegionGenerationPool.MAX_WORKERS, RegionCache.DEFAULT_CAPACITY);
	}

	private static void tick(MinecraftServer server) {
		RegionDriver driver = driver(server);

		if (driver == null) {
			return;
		}

		driver.tick(server.overworld(), RegionApproachTrigger.tracker(server));
	}

	/**
	 * Writes back dirty regions before the world saves. Regions stay resident: this is a save, not
	 * an eviction, and a player standing in a region must not have it dropped underneath them.
	 */
	private static void save(MinecraftServer server) {
		RegionDriver driver = driver(server);

		if (driver != null) {
			driver.flush();
		}
	}

	private static void stop(MinecraftServer server) {
		RegionDriver driver = driver(server);

		if (driver == null) {
			return;
		}

		server.overworld().removeAttached(ModRegistries.REGION_PIPELINE);
		driver.close();
		DwarfCraft.LOGGER.info("Region pipeline stopped: {}", driver.counts());
	}
}
