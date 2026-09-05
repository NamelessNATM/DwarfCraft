package com.dwarfcraft.sim.office;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link SeatBookData} to the save.
 *
 * <p>Hung off the overworld rather than off a per-level lookup, for the reason the link store and
 * the site book are: an entity's seats are world-tier state, written by a pass that runs before any
 * region exists, and which dimension anybody is standing in cannot decide whether a throne is empty
 * (§S6.2).
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the pass's unit tests should not pay for.
 */
public final class SeatBookStorage {
	// LEVEL is the closest vanilla category; SeatBookData.DATA_VERSION does the real migration work,
	// and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<SeatBookData> SEATS = new SavedDataType<>(
			DwarfCraft.id("seats"),
			SeatBookData::new,
			SeatBookData.CODEC,
			DataFixTypes.LEVEL);

	private SeatBookStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(SEATS);
	}

	/** The seat book for {@code server}, empty on a world nothing has stepped. Server thread only. */
	public static SeatBookData seats(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(SEATS);
	}

	/**
	 * Reads the store into memory at startup, so the first ask of a session costs a map probe rather
	 * than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		DwarfCraft.LOGGER.info("Ledgers resident: seats standing for {} entities",
				seats(server).size());
	}
}
