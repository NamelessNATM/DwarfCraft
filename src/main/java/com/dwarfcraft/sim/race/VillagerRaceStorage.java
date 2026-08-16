package com.dwarfcraft.sim.race;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link VillagerRaceData} to the save.
 *
 * <p><b>Hung off the overworld, not off the level the villager stands in.</b> A villager keeps its
 * entity uuid through a dimension change but is rebuilt as a new entity in the destination, so a
 * per-level table would hand a leashed or carted villager a different answer on the other side of a
 * portal — and losing a villager's people to a nether trip is exactly the kind of silent state loss
 * §S6.2 puts the global stores in one place to avoid.
 *
 * <p>Separate from the data itself for the reason every other store here is: touching
 * {@link DataFixTypes} initialises the whole vanilla schema, which the table's unit tests should
 * not pay for.
 */
public final class VillagerRaceStorage {
	// LEVEL is the closest vanilla category; VillagerRaceData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<VillagerRaceData> VILLAGER_RACES = new SavedDataType<>(
			DwarfCraft.id("villager_races"),
			VillagerRaceData::new,
			VillagerRaceData.CODEC,
			DataFixTypes.LEVEL);

	private VillagerRaceStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(VILLAGER_RACES);
	}

	/**
	 * Which people each live villager belongs to on {@code server}, empty on a world where nobody
	 * has been assigned one. Cheap once resident: callers ask per use rather than holding it across
	 * ticks. Server thread only.
	 */
	public static VillagerRaceData villagerRaces(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(VILLAGER_RACES);
	}

	/**
	 * Reads the table into memory at startup, so the first villager rendered in a session costs a
	 * map probe rather than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		DwarfCraft.LOGGER.info("Ledgers resident: {} villagers with a race",
				villagerRaces(server).size());
	}
}
