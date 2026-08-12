package com.dwarfcraft.sim.journal;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link JournalData} to the save.
 *
 * <p>Hung off the overworld like the pools and the ledgers: what you were told does not depend on
 * which dimension you were standing in when you were told it (§S6.2).
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the journal's unit tests should not pay for.
 */
public final class JournalStorage {
	// LEVEL is the closest vanilla category; JournalData.DATA_VERSION does the real migration work,
	// and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<JournalData> JOURNALS = new SavedDataType<>(
			DwarfCraft.id("journals"),
			JournalData::new,
			JournalData.CODEC,
			DataFixTypes.LEVEL);

	private JournalStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(JOURNALS);
	}

	/** Who was told what on {@code server}, empty on a world where nobody has learned anything. */
	public static JournalData journals(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(JOURNALS);
	}

	/**
	 * Reads the journals into memory at startup. Resident for the same reason the pools are: the
	 * reading path appends on an action a player takes in a tick, and a disk read there would be a
	 * load inside a game action (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		JournalData journals = journals(server);
		DwarfCraft.LOGGER.info("Ledgers resident: journals for {} people, {} entries and {} notes",
				journals.journalCount(), journals.size(), journals.noteCount());
	}
}
