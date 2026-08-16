package com.dwarfcraft.sim.work;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link SubjectPoolData} to the save.
 *
 * <p>Hung off the overworld with the ledgers, for the reason §S6.2 gives: what an author has read of
 * history cannot depend on which dimension they are standing in.
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the pool's unit tests should not pay for.
 */
public final class SubjectPoolStorage {
	// LEVEL is the closest vanilla category; SubjectPoolData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<SubjectPoolData> SUBJECTS = new SavedDataType<>(
			DwarfCraft.id("subject_pools"),
			SubjectPoolData::new,
			SubjectPoolData.CODEC,
			DataFixTypes.LEVEL);

	private SubjectPoolStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(SUBJECTS);
	}

	/** What everyone has to write about on {@code server}. Empty until something logs an event. */
	public static SubjectPoolData pools(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(SUBJECTS);
	}

	/**
	 * Reads the pools into memory at startup, so the first composition of a session costs a map
	 * probe rather than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		SubjectPoolData pools = pools(server);
		DwarfCraft.LOGGER.info("Ledgers resident: subject pools for {} authors", pools.size());
	}
}
