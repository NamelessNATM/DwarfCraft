package com.dwarfcraft.sim.seed;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link RegionSeedData} to a level's save.
 *
 * <p>Separate from the data itself so that the override map and its codec stay loadable without the
 * datafixer stack — {@link DataFixTypes} pulls in the whole vanilla schema on class init, which
 * unit tests should not pay for.
 */
public final class RegionSeedStorage {
	// LEVEL is the closest vanilla category; our own dataVersion does the real migration work, and
	// vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<RegionSeedData> TYPE = new SavedDataType<>(
			DwarfCraft.id("region_seeds"),
			RegionSeedData::new,
			RegionSeedData.CODEC,
			DataFixTypes.LEVEL);

	private RegionSeedStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(TYPE);
	}

	/**
	 * The override map for {@code level}, creating an empty one if the world has never pinned a
	 * region. An empty map is never written to disk — it is only dirtied by an actual pin.
	 */
	public static RegionSeedData get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** The seed to simulate a region with, honouring any pin. Server thread only. */
	public static long seedFor(ServerLevel level, int regionX, int regionZ) {
		return get(level).seedFor(level.getSeed(), regionX, regionZ);
	}
}
