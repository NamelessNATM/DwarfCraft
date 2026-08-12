package com.dwarfcraft.sim.region;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link RegionStateData} to a level's save.
 *
 * <p>Per level rather than per server: how far a region has been simulated is a fact about that
 * region in that dimension, and two dimensions' region grids are not the same grid.
 *
 * <p>Separate from the data itself so the write-back store and its codec stay loadable without
 * {@link DataFixTypes}, which initialises the whole vanilla schema on class init.
 */
public final class RegionStateStorage {
	// LEVEL is the closest vanilla category; RegionStateData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<RegionStateData> TYPE = new SavedDataType<>(
			DwarfCraft.id("region_state"),
			RegionStateData::new,
			RegionStateData.CODEC,
			DataFixTypes.LEVEL);

	private RegionStateStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(TYPE);
	}

	/**
	 * The write-back store for {@code level}, empty on a world where no region has ever been
	 * simulated. An empty store is never written to disk — only a flush of a dirty region dirties
	 * it.
	 */
	public static RegionStateData get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}
}
