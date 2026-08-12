package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link WorldHistoryData} to the save.
 *
 * <p>Hung off the overworld and read at startup: global history never waits on a region (§A1), and
 * a region catching up on a worker is handed the already-loaded snapshot rather than reaching for
 * one.
 */
public final class WorldHistoryStorage {
	// LEVEL is the closest vanilla category; WorldHistoryData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<WorldHistoryData> HISTORY = new SavedDataType<>(
			DwarfCraft.id("world_history"),
			WorldHistoryData::new,
			WorldHistoryData.CODEC,
			DataFixTypes.LEVEL);

	private WorldHistoryStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(HISTORY);
	}

	/** The world-scale state for {@code server}, empty on a world with no civilizations yet. */
	public static WorldHistoryData state(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(HISTORY);
	}

	/**
	 * The history itself. Immutable, so callers may hold it across a catch-up.
	 *
	 * <p>Every question it answers takes a year, including the ones about now: a caller that wants
	 * the present passes the present (§A8.2).
	 *
	 * <p>A snapshot, and only that. A pass that writes needs {@link #chronicle(MinecraftServer)}.
	 */
	public static WorldHistory history(MinecraftServer server) {
		return state(server).history();
	}

	/**
	 * The world's history as a scope's handle on it: reads the live record, writes back through it.
	 *
	 * <p><b>Server thread only.</b> It reads and replaces the saved record, so it is what global
	 * scope runs over — founding, and any later pass at world scale. A region catching up on a worker
	 * takes {@link #history(MinecraftServer)} instead and commits through its own path.
	 */
	public static Chronicle chronicle(MinecraftServer server) {
		return state(server).chronicle();
	}
}
