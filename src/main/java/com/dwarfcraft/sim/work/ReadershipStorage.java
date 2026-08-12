package com.dwarfcraft.sim.work;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link ReadershipData} to the save.
 *
 * <p>Hung off the overworld for the reason the content and copy ledgers are: there is one reading
 * public for the world, and whether a work is well known cannot depend on which dimension the asker
 * is standing in (§S6.2).
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the table's unit tests should not pay for.
 */
public final class ReadershipStorage {
	// LEVEL is the closest vanilla category; ReadershipData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<ReadershipData> READERSHIP = new SavedDataType<>(
			DwarfCraft.id("readership"),
			ReadershipData::new,
			ReadershipData.CODEC,
			DataFixTypes.LEVEL);

	private ReadershipStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(READERSHIP);
	}

	/** Who has read what on {@code server}, empty on a world where nobody has opened a book. */
	public static ReadershipData readership(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(READERSHIP);
	}

	/**
	 * Reads the table into memory at startup, so the first canon question of a session costs a map
	 * probe rather than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		ReadershipData readership = readership(server);
		DwarfCraft.LOGGER.info("Ledgers resident: {} readerships over {} works", readership.size(),
				readership.readWorkCount());
	}
}
