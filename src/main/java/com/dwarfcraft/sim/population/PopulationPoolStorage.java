package com.dwarfcraft.sim.population;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link PopulationPoolData} to the save.
 *
 * <p>Hung off the overworld for the same reason the figure ledger is: there is one statistical
 * layer for the world, and a debit taken while minting must not depend on which dimension the
 * caller happens to be in, nor load the origin site's region.
 *
 * <p>Separate from the data itself so the pool and its codec stay loadable without
 * {@link DataFixTypes}, which initialises the whole vanilla schema on class init.
 */
public final class PopulationPoolStorage {
	// LEVEL is the closest vanilla category; PopulationPoolData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<PopulationPoolData> TYPE = new SavedDataType<>(
			DwarfCraft.id("population"),
			PopulationPoolData::new,
			PopulationPoolData.CODEC,
			DataFixTypes.LEVEL);

	private PopulationPoolStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(TYPE);
	}

	/** The pools for {@code server}, empty on a world that has established no sites. */
	public static PopulationPoolData get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}
}
