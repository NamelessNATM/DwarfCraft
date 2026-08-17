package com.dwarfcraft.sim.territory;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link TerritoryData} to the save.
 *
 * <p>Hung off the overworld beside world history, and created implicitly: an empty record is the
 * correct reading of a world whose civilizations claim nothing — a world founded with the dial at
 * zero, or one founded before this store existed. That is the opposite of the Skeleton, where an
 * implicitly-created empty is indistinguishable from a world that has not generated one yet.
 */
public final class TerritoryStorage {
	// LEVEL is the closest vanilla category; TerritoryData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<TerritoryData> TERRITORY = new SavedDataType<>(
			DwarfCraft.id("territory"),
			TerritoryData::new,
			TerritoryData.CODEC,
			DataFixTypes.LEVEL);

	private TerritoryStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(TERRITORY);
	}

	/** The claim record for {@code server}, empty on a world whose civilizations claim nothing. */
	public static TerritoryData state(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TERRITORY);
	}

	/** What the world claims. Immutable; a pass that writes takes {@link #state}. */
	public static Territory territory(MinecraftServer server) {
		return state(server).territory();
	}
}
