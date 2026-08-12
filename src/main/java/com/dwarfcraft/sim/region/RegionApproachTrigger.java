package com.dwarfcraft.sim.region;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.registry.ModRegistries;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Where region generation is asked for: a player got near, so the region is wanted (§S4.2).
 *
 * <p><b>This is the only trigger, and it is not chunk load.</b> The hook is a server tick that reads
 * where players are, not {@code ServerChunkEvents} and not anything that fires when terrain
 * streams. Terrain is vanilla's business and runs on vanilla's schedule; history is asked for
 * because somebody approached, which is a property of where people go rather than of what the chunk
 * loader happened to do. Chunks load for portals, spawn chunks, forced chunks and teleports, none of
 * which is an approach, and one region is hundreds of chunks — hanging generation off chunk load
 * would fire constantly and for the wrong reasons.
 *
 * <p><b>The player never waits.</b> A scan queues requests on the level's
 * {@link RegionApproachTracker} and returns; nothing here generates, blocks, or touches the region
 * cache. Whatever drives generation takes queued regions at its own bounded rate, which is what
 * keeps history a beat behind terrain instead of in front of it.
 *
 * <p>Overworld only, like the ledgers it feeds: a {@link RegionPos} names a column of the world, not
 * of a dimension, so a player in the nether at the same coordinates has approached nothing.
 */
public final class RegionApproachTrigger {
	private RegionApproachTrigger() {
	}

	/** Registered once, at mod init. */
	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(RegionApproachTrigger::onServerTick);
	}

	/** The tracker for {@code server}, created on first use. Server thread only. */
	public static RegionApproachTracker tracker(MinecraftServer server) {
		Objects.requireNonNull(server, "server");
		return server.overworld().getAttachedOrCreate(ModRegistries.REGION_APPROACH);
	}

	private static void onServerTick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();

		// The interval is checked before anyone's position is read, so a non-scan tick costs one
		// modulo and nothing else — this runs twenty times a second forever.
		if (!RegionApproachTracker.isScanTick(overworld.getGameTime())) {
			return;
		}

		List<ServerPlayer> players = overworld.players();

		if (players.isEmpty()) {
			return;
		}

		List<BlockPos> viewers = new ArrayList<>(players.size());

		for (ServerPlayer player : players) {
			viewers.add(player.blockPosition());
		}

		List<RegionPos> requested = tracker(server).scan(viewers);

		if (!requested.isEmpty()) {
			DwarfCraft.LOGGER.debug("Approached {}", requested);
		}
	}
}
